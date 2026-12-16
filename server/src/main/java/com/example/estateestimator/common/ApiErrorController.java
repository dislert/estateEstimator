package com.example.estateestimator.common;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Единый обработчик /error: даже ошибки контейнера/фильтров возвращают ApiError
 * с тем же traceId, что и исходный запрос.
 */
@RestController
public class ApiErrorController implements ErrorController {

    @RequestMapping("/error")
    public ResponseEntity<ApiError> error(HttpServletRequest request, HttpServletResponse response) {
        int status = resolveStatus(request);
        String traceId = resolveTraceId(request);
        response.setHeader(TraceContext.HEADER, traceId);
        String path = resolvePath(request);
        ApiError body = new ApiError(
                OffsetDateTime.now(),
                status,
                errorCode(status),
                message(status),
                path,
                traceId,
                null);
        return ResponseEntity.status(status)
                .header(TraceContext.HEADER, traceId)
                .body(body);
    }

    private static int resolveStatus(HttpServletRequest request) {
        Object value = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (value instanceof Number number) {
            int status = number.intValue();
            if (status >= 400 && status <= 599) {
                return status;
            }
        }
        return HttpStatus.INTERNAL_SERVER_ERROR.value();
    }

    private static String resolvePath(HttpServletRequest request) {
        Object value = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        if (value instanceof String path && !path.isBlank()) {
            return path;
        }
        return request.getRequestURI();
    }

    private static String resolveTraceId(HttpServletRequest request) {
        Object attr = request.getAttribute(TraceContext.REQUEST_ATTRIBUTE);
        if (attr instanceof String value && !value.isBlank()) {
            return value;
        }
        String current = TraceContext.current();
        if (current != null && !current.isBlank()) {
            return current;
        }
        String generated = UUID.randomUUID().toString();
        request.setAttribute(TraceContext.REQUEST_ATTRIBUTE, generated);
        return generated;
    }

    private static String errorCode(int status) {
        return switch (status) {
            case 400 -> "bad_request";
            case 401 -> "unauthorized";
            case 403 -> "forbidden";
            case 404 -> "not_found";
            case 405 -> "method_not_allowed";
            case 415 -> "unsupported_media_type";
            case 429 -> "too_many_requests";
            default -> status >= 500 ? "internal_error" : "request_error";
        };
    }

    private static String message(int status) {
        return switch (status) {
            case 400 -> "Некорректный запрос";
            case 401 -> "Требуется аутентификация";
            case 403 -> "Доступ запрещён";
            case 404 -> "Ресурс не найден";
            case 405 -> "Метод не поддерживается";
            case 415 -> "Неподдерживаемый тип содержимого";
            case 429 -> "Превышен лимит запросов";
            default -> status >= 500
                    ? "Внутренняя ошибка сервера"
                    : "Ошибка обработки запроса";
        };
    }
}
