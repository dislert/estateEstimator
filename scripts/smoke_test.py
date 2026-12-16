#!/usr/bin/env python3
"""Smoke-проверка запущенного Estate Estimator API.

Использование:
    python3 scripts/smoke_test.py [BASE_URL]

Опционально админские сценарии:
    ADMIN_EMAIL=admin@example.com ADMIN_PASSWORD=password123 \
        python3 scripts/smoke_test.py http://localhost:8080
"""
from __future__ import annotations

import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

BASE_URL = (sys.argv[1] if len(sys.argv) > 1 else os.environ.get("BASE_URL", "http://localhost:8080")).rstrip("/")
RUN_ID = f"{int(time.time())}-{uuid.uuid4().hex[:6]}"
PREFIX = f"smoke-{RUN_ID}"
PASSWORD = "password123"


class Response:
    def __init__(self, status: int, headers: dict[str, str], text: str):
        self.status = status
        self.headers = {key.lower(): value for key, value in headers.items()}
        self.text = text

    def json(self):
        if not self.text:
            return None
        return json.loads(self.text)

    def trace_id(self) -> str:
        return self.headers.get("x-trace-id", "")


def request(method: str, path: str, *, body=None, token=None, raw: bytes | None = None,
            content_type: str | None = None) -> Response:
    headers: dict[str, str] = {}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    data = raw
    if body is not None:
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        headers["Content-Type"] = "application/json"
    if content_type:
        headers["Content-Type"] = content_type
    req = urllib.request.Request(BASE_URL + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return Response(resp.status, dict(resp.headers), resp.read().decode("utf-8"))
    except urllib.error.HTTPError as error:
        return Response(error.code, dict(error.headers), error.read().decode("utf-8"))


def expect(condition: bool, message: str) -> None:
    if not condition:
        raise AssertionError(message)


def expect_status(resp: Response, expected: int, label: str) -> Response:
    expect(resp.status == expected,
           f"{label}: ожидали HTTP {expected}, получили {resp.status}: {resp.text[:500]}")
    return resp


def expect_error(resp: Response, expected_status: int, expected_error: str, label: str,
                 expected_field: str | None = None) -> dict:
    expect_status(resp, expected_status, label)
    body = resp.json()
    expect(isinstance(body, dict), f"{label}: тело ошибки не JSON-объект: {resp.text[:300]}")
    expect(body.get("error") == expected_error,
           f"{label}: ожидали error={expected_error}, получили {body.get('error')}")
    trace_id = resp.trace_id()
    expect(bool(trace_id), f"{label}: нет заголовка X-Trace-Id")
    expect(body.get("traceId") == trace_id,
           f"{label}: traceId в теле ({body.get('traceId')}) != X-Trace-Id ({trace_id})")
    if expected_field is not None:
        field_errors = body.get("fieldErrors") or {}
        expect(expected_field in field_errors,
               f"{label}: нет fieldErrors['{expected_field}']: {body}")
    return body


def step(name: str) -> None:
    print(f"[smoke] {name}")


def register(role: str) -> dict:
    email = f"{PREFIX}-{role}-{uuid.uuid4().hex[:8]}@example.com"
    resp = request("POST", "/api/v1/auth/register", body={
        "email": email,
        "password": PASSWORD,
        "firstName": "Smoke",
        "lastName": "Test",
        "role": role,
    })
    expect_status(resp, 201, f"register {role}")
    data = resp.json()
    expect(bool(data.get("accessToken")), f"register {role}: нет accessToken")
    expect(data["user"]["email"] == email, f"register {role}: email не совпал")
    expect(role in data["user"]["roles"], f"register {role}: роль не назначена")
    return {
        "email": email,
        "password": PASSWORD,
        "token": data["accessToken"],
        "id": data["user"]["id"],
    }


def login(email: str, password: str, expected_status: int = 200) -> dict:
    resp = request("POST", "/api/v1/auth/login", body={"email": email, "password": password})
    expect_status(resp, expected_status, f"login {email}")
    return resp.json()


def property_body(title: str, city: str) -> dict:
    return {
        "title": title,
        "description": "Smoke test property",
        "price": 250000.00,
        "currency": "USD",
        "propertyType": "apartment",
        "area": 75.00,
        "rooms": 4,
        "bedrooms": 2,
        "location": {
            "zipCode": "23220",
            "country": "US",
            "region": "VA",
            "city": city,
            "street": "W Grace St",
            "houseNumber": "100",
            "latitude": 37.54810000,
            "longitude": -77.45380000,
        },
    }


def multipart_csv(filename: str, content: str) -> tuple[bytes, str]:
    boundary = "----SmokeBoundary" + uuid.uuid4().hex
    body = (
        f"--{boundary}\r\n"
        f'Content-Disposition: form-data; name="file"; filename="{filename}"\r\n'
        "Content-Type: text/csv\r\n\r\n"
        f"{content}\r\n"
        f"--{boundary}--\r\n"
    ).encode("utf-8")
    return body, f"multipart/form-data; boundary={boundary}"


def main() -> None:
    print(f"[smoke] base URL: {BASE_URL}, run: {RUN_ID}")

    step("health")
    health = expect_status(request("GET", "/actuator/health"), 200, "health")
    expect((health.json() or {}).get("status") == "UP", f"health не UP: {health.text}")

    step("auth + trace id")
    first_401 = request("GET", "/api/v1/users/me")
    second_401 = request("GET", "/api/v1/users/me")
    expect_error(first_401, 401, "unauthorized", "me without token")
    expect_error(second_401, 401, "unauthorized", "me without token #2")
    expect(first_401.trace_id() != second_401.trace_id(), "Trace ID должен быть уникальным на каждый запрос")

    owner = register("owner")
    buyer = register("buyer")
    stranger = register("buyer")
    expect_status(request("GET", "/api/v1/users/me", token=owner["token"]), 200, "owner /me")

    step("role separation")
    city = f"SmokeCity-{RUN_ID}"
    expect_error(
        request("POST", "/api/v1/properties", body=property_body("Forbidden", city), token=buyer["token"]),
        403, "forbidden", "buyer create property")
    expect_error(
        request("POST", f"/api/v1/admin/users/{owner['id']}/block", token=buyer["token"]),
        403, "forbidden", "buyer admin endpoint")

    step("property create / edit / publish")
    created = expect_status(
        request("POST", "/api/v1/properties", body=property_body("Smoke draft", city), token=owner["token"]),
        201, "create property").json()
    property_id = created["id"]
    expect(created["status"] == "draft", "новое объявление должно быть draft")

    edited_body = property_body("Smoke edited", city)
    edited_body["price"] = 275000.00
    edited = expect_status(
        request("PUT", f"/api/v1/properties/{property_id}", body=edited_body, token=owner["token"]),
        200, "edit property").json()
    expect(edited["id"] == property_id, "PUT не должен создавать новое объявление")
    expect(edited["title"] == "Smoke edited" and float(edited["price"]) == 275000.0,
           f"PUT не обновил поля: {edited}")

    mine = expect_status(request("GET", "/api/v1/properties/mine", token=owner["token"]), 200, "my properties").json()
    expect(any(item["id"] == property_id for item in mine), "объявление не найдено в /properties/mine")

    published = expect_status(
        request("POST", f"/api/v1/properties/{property_id}/publish", token=owner["token"]),
        200, "publish property").json()
    expect(published["status"] == "published", "статус после публикации не published")
    expect_error(
        request("PUT", f"/api/v1/properties/{property_id}", body=edited_body, token=stranger["token"]),
        403, "forbidden", "stranger edit property")

    step("search and filters")
    found = expect_status(
        request("GET", f"/api/v1/properties/search?city={urllib.parse.quote(city)}&minBedrooms=1&sort=price_asc"),
        200, "search published").json()
    expect(found["totalElements"] >= 1, "опубликованное объявление не найдено поиском")
    expect(any(item["id"] == property_id for item in found["content"]), "id объявления отсутствует в выдаче")

    draft_city = f"SmokeDraft-{RUN_ID}"
    expect_status(
        request("POST", "/api/v1/properties", body=property_body("Smoke hidden draft", draft_city),
                token=owner["token"]),
        201, "create draft for search")
    hidden = expect_status(
        request("GET", f"/api/v1/properties/search?city={urllib.parse.quote(draft_city)}"),
        200, "search draft").json()
    expect(hidden["totalElements"] == 0, "черновик не должен попадать в поиск")
    expect_error(
        request("GET", "/api/v1/properties/search?sort=unknown"),
        400, "invalid_search_query", "invalid search sort")

    step("analytics")
    estimate = expect_status(
        request("GET", "/api/v1/analytics/rent-estimate?zipCode=23220&area=75&bedrooms=2"),
        200, "rent-estimate").json()
    expect(estimate["status"] in ("available", "no_data"), f"неожиданный статус аренды: {estimate}")
    if estimate["status"] == "available":
        expect(isinstance(estimate.get("estimatedMonthlyRent"), (int, float)),
               "нет estimatedMonthlyRent")
    gross = expect_status(
        request("GET", "/api/v1/analytics/gross-yield?price=250000&priceCurrency=USD"
                       "&zipCode=23220&area=75&bedrooms=2"),
        200, "gross-yield").json()
    expect(gross["status"] in ("available", "no_data"), f"неожиданный статус доходности: {gross}")
    history = expect_status(
        request("GET", "/api/v1/analytics/rent-history?zipCode=23220&area=75&bedrooms=2"),
        200, "rent-history").json()
    expect(isinstance(history.get("points"), list), "rent-history без points")
    expect_error(request("GET", "/api/v1/analytics/market-history"),
                 400, "invalid_analytics_query", "market-history without filters")
    expect_error(request("GET", "/api/v1/analytics/rent-estimate?zipCode=23220&area=0&bedrooms=2"),
                 400, "invalid_rental_input", "rent-estimate invalid area")
    expect_error(request("GET", "/api/v1/analytics/rent-estimate?area=75&bedrooms=2"),
                 400, "missing_parameter", "rent-estimate missing zipCode", "zipCode")

    step("applications and chat")
    application_body = {"propertyId": property_id, "message": "Smoke application"}
    application = expect_status(
        request("POST", "/api/v1/applications", body=application_body, token=buyer["token"]),
        201, "create application").json()
    application_id = application["id"]
    chat_id = application["chatId"]
    expect(application["status"] == "new", "новая заявка должна быть new")
    expect(bool(chat_id), "заявка не создала chatId")
    expect_error(request("POST", "/api/v1/applications", body=application_body, token=buyer["token"]),
                 409, "active_application_exists", "duplicate active application")

    buyer_apps = expect_status(request("GET", "/api/v1/applications", token=buyer["token"]), 200, "buyer apps").json()
    expect(any(item["id"] == application_id for item in buyer_apps), "заявка не найдена у покупателя")
    owner_apps = expect_status(
        request("GET", "/api/v1/applications?role=owner", token=owner["token"]), 200, "owner apps").json()
    expect(any(item["id"] == application_id for item in owner_apps), "заявка не найдена у владельца")
    expect_error(request("GET", "/api/v1/applications?role=admin", token=buyer["token"]),
                 400, "invalid_application", "invalid application role")
    expect_error(request("GET", f"/api/v1/chats/{chat_id}/messages", token=stranger["token"]),
                 403, "chat_access_denied", "stranger chat history")

    msg1 = expect_status(
        request("POST", f"/api/v1/chats/{chat_id}/messages", body={"text": "Hello from buyer"},
                token=buyer["token"]),
        201, "buyer message").json()
    msg2 = expect_status(
        request("POST", f"/api/v1/chats/{chat_id}/messages", body={"text": "Reply from owner"},
                token=owner["token"]),
        201, "owner message").json()
    expect_error(request("POST", f"/api/v1/chats/{chat_id}/messages", body={"text": "  "},
                         token=buyer["token"]),
                 400, "validation_error", "empty chat message", "text")

    history_response = expect_status(
        request("GET", f"/api/v1/chats/{chat_id}/messages?page=0&size=10", token=buyer["token"]),
        200, "chat history").json()
    texts = [item["text"] for item in history_response["content"]]
    expect(texts[-2:] == [msg1["text"], msg2["text"]], f"история сообщений нарушена: {texts}")
    expect(history_response["totalElements"] >= 2, "totalElements истории меньше 2")

    chat_before = expect_status(request("GET", f"/api/v1/chats/{chat_id}", token=owner["token"]),
                                200, "chat details").json()
    expect(chat_before["unreadCount"] >= 1, "у владельца должен быть непрочитанный сообщение")
    read_owner = expect_status(
        request("POST", f"/api/v1/chats/{chat_id}/read", token=owner["token"]), 200, "owner mark read").json()
    expect(read_owner["markedCount"] >= 1, "markRead не отметил сообщения")
    expect_status(request("POST", f"/api/v1/chats/{chat_id}/read", token=buyer["token"]), 200, "buyer mark read")
    history_after = expect_status(
        request("GET", f"/api/v1/chats/{chat_id}/messages", token=owner["token"]),
        200, "history after read").json()
    expect(all(item["isRead"] for item in history_after["content"]), "не все сообщения прочитаны")

    status_update = expect_status(
        request("PATCH", f"/api/v1/applications/{application_id}/status", body={"status": "in_progress"},
                token=owner["token"]),
        200, "owner updates application status").json()
    expect(status_update["status"] == "in_progress", "статус заявки не обновился")
    expect_error(
        request("PATCH", f"/api/v1/applications/{application_id}/status", body={"status": "closed"},
                token=buyer["token"]),
        403, "application_access_denied", "buyer updates status")
    expect_error(
        request("PATCH", f"/api/v1/applications/{application_id}/status", body={"status": "new"},
                token=owner["token"]),
        409, "invalid_application_status", "invalid status transition")

    cancelled = expect_status(
        request("POST", f"/api/v1/applications/{application_id}/cancel", token=buyer["token"]),
        200, "buyer cancels application").json()
    expect(cancelled["status"] == "cancelled", "заявка не отменена")
    second_application = expect_status(
        request("POST", "/api/v1/applications", body=application_body, token=buyer["token"]),
        201, "re-apply after cancel").json()
    expect(second_application["chatId"] == chat_id, "диалог не переиспользован после отмены заявки")

    admin_email = os.environ.get("ADMIN_EMAIL")
    admin_password = os.environ.get("ADMIN_PASSWORD")
    if admin_email and admin_password:
        step("admin: login, block/unblock, HUD import, unpublish")
        admin_login = login(admin_email, admin_password)
        admin = {
            "token": admin_login["accessToken"],
            "id": admin_login["user"]["id"],
        }
        expect("admin" in admin_login["user"]["roles"], "у ADMIN_EMAIL нет роли admin")

        blocked = expect_status(
            request("POST", f"/api/v1/admin/users/{stranger['id']}/block", token=admin["token"]),
            200, "block user").json()
        expect(blocked["blocked"] is True, "пользователь не заблокирован")
        expect_error(request("POST", "/api/v1/auth/login",
                             body={"email": stranger["email"], "password": stranger["password"]}),
                     403, "account_blocked", "blocked login")
        expect_error(request("GET", "/api/v1/users/me", token=stranger["token"]),
                     401, "unauthorized", "blocked user's old JWT")
        expect_error(request("POST", f"/api/v1/admin/users/{admin['id']}/block", token=admin["token"]),
                     400, "invalid_admin_operation", "admin self-block")
        unblocked = expect_status(
            request("POST", f"/api/v1/admin/users/{stranger['id']}/unblock", token=admin["token"]),
            200, "unblock user").json()
        expect(unblocked["blocked"] is False, "пользователь не разблокирован")
        login(stranger["email"], stranger["password"])

        hud_zip = "SMK" + uuid.uuid4().hex[:10].upper()
        valid_csv = (
            "zip_code,bedrooms,median_rent,fiscal_year\n"
            f"{hud_zip},1,1100.00,2026\n"
            f"{hud_zip},2,1300.00,2026\n"
        )
        raw, ctype = multipart_csv("hud.csv", valid_csv)
        imported = expect_status(
            request("POST", "/api/v1/admin/hud/import", token=admin["token"], raw=raw, content_type=ctype),
            200, "HUD import").json()
        expect(imported["processed"] == 2 and imported["inserted"] == 2 and imported["updated"] == 0,
               f"неожиданный результат первого импорта HUD: {imported}")

        raw, ctype = multipart_csv("hud.csv", valid_csv)
        updated = expect_status(
            request("POST", "/api/v1/admin/hud/import", token=admin["token"], raw=raw, content_type=ctype),
            200, "HUD re-import").json()
        expect(updated["inserted"] == 0 and updated["updated"] == 2,
               f"повторный импорт HUD должен обновлять строки: {updated}")

        hud_estimate = expect_status(
            request("GET", f"/api/v1/analytics/rent-estimate?zipCode={hud_zip}&area=75&bedrooms=2"),
            200, "HUD rent-estimate").json()
        expect(hud_estimate["status"] == "available" and float(hud_estimate["estimatedMonthlyRent"]) == 1300.0,
               f"оценка после импорта HUD неверна: {hud_estimate}")

        invalid_csv = (
            "zip_code,bedrooms,median_rent,fiscal_year\n"
            f"{hud_zip},3,1600.00,2026\n"
            f"{hud_zip},4,-1,2026\n"
        )
        raw, ctype = multipart_csv("hud.csv", invalid_csv)
        invalid = expect_error(
            request("POST", "/api/v1/admin/hud/import", token=admin["token"], raw=raw, content_type=ctype),
            400, "invalid_hud_csv", "invalid HUD import", "row 3")
        expect(invalid["status"] == 400, "некорректный статус ошибки HUD")
        expect_error(
            request("POST", "/api/v1/admin/hud/import", token=admin["token"],
                    raw=b"", content_type="multipart/form-data; boundary=----SmokeBoundary"),
            400, "missing_parameter", "HUD import without file", "file")

        archived = expect_status(
            request("POST", f"/api/v1/admin/properties/{property_id}/unpublish", token=admin["token"]),
            200, "admin unpublish").json()
        expect(archived["status"] == "archived", "админ не снял объявление")
        after_unpublish = expect_status(
            request("GET", f"/api/v1/properties/search?city={urllib.parse.quote(city)}"),
            200, "search after admin unpublish").json()
        expect(after_unpublish["totalElements"] == 0, "снятое объявление осталось в поиске")
    else:
        print("[smoke] admin section skipped (ADMIN_EMAIL / ADMIN_PASSWORD не заданы)")

    print("[smoke] OK — все проверки пройдены")


if __name__ == "__main__":
    try:
        main()
    except AssertionError as error:
        print(f"[smoke] FAIL: {error}", file=sys.stderr)
        sys.exit(1)
    except Exception as error:  # noqa: BLE001
        print(f"[smoke] ERROR: {type(error).__name__}: {error}", file=sys.stderr)
        sys.exit(1)
