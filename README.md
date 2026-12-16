# Estate Estimator — серверная часть

Backend на Spring Boot 4 (Java 21), PostgreSQL + PostGIS, MinIO/S3, Flyway, JWT.
Покрывает регистрацию/авторизацию, объявления и фото, поиск с геофильтрами,
аналитику аренды/доходности, заявки и чаты, а также административные функции
(блокировка пользователей, снятие объявлений, импорт HUD CSV).

## Состав репозитория

- `server/` — Spring Boot приложение, миграции Flyway, тесты, Swagger-спецификации.
- `docker-compose.yml` — приложение + PostgreSQL/PostGIS + MinIO.
- `.env.example` — пример окружения для локального запуска.
- `.env.test-stand.example` — шаблон окружения для тестового стенда.
- `docs/` — OpenAPI-спецификации и Swagger UI.
- `infra/` — init-скрипты PostGIS (MinIO init-скрипт лежит в `infra/minio`).

## Что реализовано в серверной части

- Поиск `GET /api/v1/properties/search`: фильтры, пагинация, сортировки, гео-радиус; в каждой карточке есть `photoUrl` первого фото.
- Публичная карточка `GET /api/v1/properties/{id}/public`: полное описание, локация и фото, но только для статуса `published` (иначе `404 property_not_found`).
- Кабинет владельца `GET /api/v1/properties/mine`: список со статусами и `photoUrl`; создание/автосохранение/публикация/фото — существующие owner-эндпоинты.
- Админка:
  - `GET /api/v1/admin/users?q=` — поиск пользователей по email/имени/фамилии;
  - `GET /api/v1/admin/properties?q=&status=` — поиск объявлений по названию/городу/ZIP/email владельца и фильтр статуса;
  - действия block/unblock/unpublish и импорт HUD CSV.
- Заявки и чаты: списки и диалоги содержат `propertyTitle` и `propertyPhotoUrl`, не требуя дополнительных запросов по ID.
- Realtime-чат: STOMP over WebSocket на `/ws/chat` (подробности в `docs/websocket.md`).
- Ошибки: единый `ApiError` с `traceId` и заголовком `X-Trace-Id`.

## Требования

- Для запуска через Docker: Docker Engine 24+ и Docker Compose v2.
- Для локальной сборки/тестов: JDK 21 и Maven Wrapper (`server/mvnw`).
- Для интеграционных тестов нужен работающий Docker (Testcontainers поднимает PostgreSQL/PostGIS).
  Без Docker интеграционные классы пропускаются (`disabledWithoutDocker = true`), unit-тесты выполняются.

## Быстрый запуск локально (Docker Compose)

```bash
cp .env.example .env
# при необходимости поправьте порты/секреты
docker compose up -d --build
```

Проверка:

```bash
docker compose ps
curl http://localhost:8080/actuator/health
```

- API: `http://localhost:8080/api/v1/...`
- Swagger UI: `http://localhost:8080/docs/index.html`
- OpenAPI JSON/YAML: `http://localhost:8080/docs/openapi-admin.json` и др.
- MinIO API: `http://localhost:9000`, консоль: `http://localhost:9001` (проброшена только на `127.0.0.1`).

Логи:

```bash
docker compose logs -f ee_app
```

Остановка:

```bash
docker compose down          # контейнеры и сеть, данные в volumes сохраняются
docker compose down -v       # ВНИМАНИЕ: удаляет volume БД и MinIO
```

## Запуск на тестовом стенде

1. На машине стенда скопируйте шаблон окружения и заполните значения:

   ```bash
   cp .env.test-stand.example .env
   ```

   Обязательно замените:

   - `POSTGRES_PASSWORD` — пароль БД;
   - `MINIO_ROOT_PASSWORD` и `S3_SECRET_KEY` — пароль MinIO (для встроенного MinIO
     `S3_ACCESS_KEY`/`S3_SECRET_KEY` должны совпадать с `MINIO_ROOT_USER`/`MINIO_ROOT_PASSWORD`);
   - `JWT_SECRET` — случайная строка минимум 32 байта, например `openssl rand -base64 48`;
   - `S3_PUBLIC_URL` — публичный URL MinIO, доступный браузеру клиентов,
     например `http://<host-стенда>:9000` (не `localhost`, иначе фото не откроются с других машин);
   - `POSTGRES_DB`, `POSTGRES_USERNAME`, `S3_BUCKET` — при необходимости.

2. Профиль данных:

   - `SPRING_PROFILES_ACTIVE=` (пусто) — чистая БД: Flyway накатывает только схему и справочники;
   - `SPRING_PROFILES_ACTIVE=dev` — дополнительно загружаются тестовые данные из `db/dev` (V100, V101).
     Используйте только на тестовом стенде.

3. Запуск:

   ```bash
   docker compose up -d --build
   docker compose ps
   curl -fsS http://localhost:8080/actuator/health
   ```

   `ee_app` ждёт healthy-состояния `ee_db` и `ee_minio`, Flyway-миграции выполняются
   автоматически при старте приложения (Hibernate `ddl-auto=validate`).

4. Порты и доступ:

   - приложение (`APP_PORT`, по умолчанию `8080`) и MinIO API (`MINIO_PORT`, `9000`) публикуются наружу;
   - PostgreSQL (`127.0.0.1:${POSTGRES_PORT}`) и консоль MinIO (`127.0.0.1:${MINIO_CONSOLE_PORT}`)
     доступны только с хоста стенда;
   - для доступа к консоли MinIO используйте SSH-туннель:
     `ssh -L 9001:127.0.0.1:9001 user@host`.

5. Обновление приложения после изменений кода:

   ```bash
   git pull
   docker compose up -d --build ee_app
   docker compose logs -f ee_app
   ```

### Создание администратора

Публичная регистрация разрешает только роли `buyer` и `owner`. Администратор создаётся
через регистрацию + назначение роли в БД:

```bash
# 1) зарегистрируйте пользователя через API (например, как buyer)
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@example.com","password":"password123","firstName":"Admin","lastName":"User","role":"buyer"}'

# 2) выдайте роль admin
docker compose exec -T ee_db psql -U estimator -d estimator -c \
  "INSERT INTO user_roles (user_id, role_id)
   SELECT u.id, r.id FROM users u, roles r
   WHERE u.email = 'admin@example.com' AND r.code = 'admin'
   ON CONFLICT DO NOTHING;"

# 3) войдите заново — новый JWT уже будет содержать роль admin
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@example.com","password":"password123"}'
```

Если вы меняли `POSTGRES_USERNAME`/`POSTGRES_DB`, подставьте их в `psql -U ... -d ...`.

## Конфигурация окружения

Основные переменные (см. `.env.example` и `.env.test-stand.example`):

| Переменная | Назначение | По умолчанию |
|---|---|---|
| `APP_PORT` | Порт приложения на хосте | `8080` |
| `SPRING_PROFILES_ACTIVE` | Профиль Spring (`dev` — тестовые данные) | пусто |
| `POSTGRES_DB` / `POSTGRES_USERNAME` / `POSTGRES_PASSWORD` | Доступ к PostgreSQL | — |
| `POSTGRES_PORT` | Порт PostgreSQL на `127.0.0.1` | `5432` |
| `MINIO_ROOT_USER` / `MINIO_ROOT_PASSWORD` | Root-доступ MinIO | — |
| `MINIO_PORT` / `MINIO_CONSOLE_PORT` | Порты MinIO API / консоли | `9000` / `9001` |
| `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_REGION` | Параметры S3 | — |
| `S3_PUBLIC_URL` | Публичный URL MinIO для ссылок на фото | `http://localhost:9000` |
| `S3_PUBLIC_READ` | Публичное чтение объектов | `true` |
| `JWT_SECRET`, `JWT_TTL_MINUTES` | Секрет HS256 (>= 32 байт) и время жизни JWT | dev-секрет / `60` |
| `PHOTON_BASE_URL`, `PHOTON_USER_AGENT`, `PHOTON_CONNECT_TIMEOUT_MS`, `PHOTON_READ_TIMEOUT_MS` | Прокси геокодирования Photon | `https://photon.komoot.io` / таймауты 3000/5000 мс |
| `RATE_LIMIT_LOGIN_PER_MINUTE`, `RATE_LIMIT_REGISTER_PER_MINUTE` | Лимиты попыток на IP в минуту | `5` / `10` |

## Тестирование

### Автотесты

```bash
cd server
JAVA_HOME=/path/to/jdk-21 ./mvnw clean test
# если Java 21 уже в PATH:
./mvnw clean test
```

Покрытие основных сценариев:

- `AuthFlowTest`, `AuthRateLimitTest` — регистрация, вход, logout/отзыв JWT, роли, rate limit;
- `PropertyFlowTest` — создание/редактирование (автосохранение PUT), фото, публикация, снятие, разграничение владельцев;
- `PropertySearchIntegrationTest` — поиск, фильтры, пагинация, сортировки, PostGIS-радиус;
- `RentalEstimateIntegrationTest`, `YieldAndHistoryIntegrationTest` — аренда, доходность, история HUD и рыночная аналитика;
- `ApplicationChatIntegrationTest` — заявки, автосоздание диалога, сообщения, история, прочтение, пагинация, доступ участников;
- `AdminIntegrationTest` — блокировка/разблокировка, запрет старых JWT, снятие объявлений, импорт HUD CSV, upsert, ошибки;
- `ErrorHandlingIntegrationTest` — единый формат ошибок и `X-Trace-Id`/`traceId` для 400/401/403/404/405/409/500;
- `MigrationsTest` — проверка миграций и ограничений БД.

### Smoke-проверка запущенного стенда

```bash
# базовые сценарии (регистрация, объявления, поиск, аналитика, заявки/чат, роли)
python3 scripts/smoke_test.py http://localhost:8080

# дополнительно админские сценарии (блокировка и импорт HUD)
ADMIN_EMAIL=admin@example.com ADMIN_PASSWORD=password123 \
  python3 scripts/smoke_test.py http://localhost:8080
```

Скрипт создаёт тестовые сущности с уникальными email/названиями; на тестовом стенде
данные можно удалить вручную после проверки.

### Импорт HUD CSV вручную

Формат:

```csv
zip_code,bedrooms,median_rent,fiscal_year
23220,1,1830.00,2026
23220,2,2010.00,2026
23220,3,2520.00,2026
23220,4,3100.00,2026
```

```bash
curl -X POST http://localhost:8080/api/v1/admin/hud/import \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -F 'file=@hud.csv;type=text/csv'
```

Импорт атомарный: сначала валидируется весь файл, при ошибке ничего не записывается
(400 `invalid_hud_csv`, ошибки по строкам в `fieldErrors`). Успешные строки
вставляются/обновляются по ключу `(zip_code, bedrooms, fiscal_year)`.

## Ошибки и Trace ID

Каждый HTTP-запрос получает UUID трассировки:

- заголовок ответа `X-Trace-Id`;
- поле `traceId` в JSON-теле ошибки;
- префикс `[traceId:...]` в логах приложения.

Единый формат ошибки:

```json
{
  "timestamp": "2026-12-16T12:00:00Z",
  "status": 400,
  "error": "missing_parameter",
  "message": "Обязательный параметр запроса отсутствует: zipCode",
  "path": "/api/v1/analytics/rent-estimate",
  "traceId": "6f1c9e0e-6f66-4b7f-9f44-6f7d0a1c2b3d",
  "fieldErrors": {"zipCode": "is required"}
}
```

## Документация API

- Swagger UI: `/docs/index.html`
- Спецификации в `docs/`:
  - `openapi-auth.yaml`
  - `openapi-property-search.json`
  - `openapi-applications-chats.json`
  - `openapi-admin.json`
  - `websocket.md` — контракт STOMP/WebSocket для чатов

Статические копии для раздачи приложением лежат в `server/src/main/resources/static/docs/`.
При изменении спецификаций обновляйте копии в обоих местах.

