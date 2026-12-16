package com.example.estateestimator.common;

import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.example.estateestimator.admin.exception.HudImportException;
import com.example.estateestimator.admin.exception.InvalidAdminOperationException;
import com.example.estateestimator.admin.exception.InvalidHudCsvException;
import com.example.estateestimator.analytics.exception.InvalidAnalyticsQueryException;
import com.example.estateestimator.application.exception.ActiveApplicationExistsException;
import com.example.estateestimator.application.exception.ApplicationAccessDeniedException;
import com.example.estateestimator.application.exception.ApplicationNotFoundException;
import com.example.estateestimator.application.exception.InvalidApplicationException;
import com.example.estateestimator.application.exception.InvalidApplicationStatusException;
import com.example.estateestimator.auth.exception.EmailAlreadyUsedException;
import com.example.estateestimator.chat.exception.ChatAccessDeniedException;
import com.example.estateestimator.chat.exception.ChatNotFoundException;
import com.example.estateestimator.chat.exception.InvalidChatRequestException;
import com.example.estateestimator.geo.exception.GeocodeNotFoundException;
import com.example.estateestimator.geo.exception.GeocodingProviderException;
import com.example.estateestimator.geo.exception.GeocodingTimeoutException;
import com.example.estateestimator.geo.exception.InvalidGeoQueryException;
import com.example.estateestimator.property.exception.InvalidPropertyStatusException;
import com.example.estateestimator.property.exception.PhotoNotFoundException;
import com.example.estateestimator.property.exception.PropertyAccessDeniedException;
import com.example.estateestimator.property.exception.PropertyNotFoundException;
import com.example.estateestimator.rental.exception.InvalidRentalInputException;
import com.example.estateestimator.search.exception.InvalidSearchQueryException;
import com.example.estateestimator.storage.InvalidPhotoException;
import com.example.estateestimator.storage.PhotoStorageException;
import com.example.estateestimator.user.exception.AccountBlockedException;
import com.example.estateestimator.user.exception.UserNotFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError validation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        return new ApiError(java.time.OffsetDateTime.now(), HttpStatus.BAD_REQUEST.value(), "validation_error",
                "Ошибка валидации запроса", request.getRequestURI(), TraceContext.current(), fieldErrors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError unreadableBody(HttpMessageNotReadableException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.BAD_REQUEST.value(), "malformed_request",
                "Некорректное тело запроса", request.getRequestURI());
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError missingParameter(MissingServletRequestParameterException ex, HttpServletRequest request) {
        String name = ex.getParameterName();
        return new ApiError(java.time.OffsetDateTime.now(), HttpStatus.BAD_REQUEST.value(),
                "missing_parameter", "Обязательный параметр запроса отсутствует: " + name,
                request.getRequestURI(), TraceContext.current(),
                Map.of(name, "is required"));
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError missingPart(MissingServletRequestPartException ex, HttpServletRequest request) {
        String name = ex.getRequestPartName();
        return new ApiError(java.time.OffsetDateTime.now(), HttpStatus.BAD_REQUEST.value(),
                "missing_parameter", "Обязательная часть запроса отсутствует: " + name,
                request.getRequestURI(), TraceContext.current(),
                Map.of(name, "is required"));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError typeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String name = ex.getName();
        return new ApiError(java.time.OffsetDateTime.now(), HttpStatus.BAD_REQUEST.value(),
                "invalid_parameter", "Некорректное значение параметра: " + name,
                request.getRequestURI(), TraceContext.current(),
                Map.of(name, "invalid value"));
    }

    @ExceptionHandler(MultipartException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError invalidMultipart(MultipartException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.BAD_REQUEST.value(), "invalid_multipart",
                "Некорректный multipart-запрос", request.getRequestURI());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ApiError resourceNotFound(NoResourceFoundException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.NOT_FOUND.value(), "not_found",
                "Ресурс не найден", request.getRequestURI());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    ApiError methodNotAllowed(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.METHOD_NOT_ALLOWED.value(), "method_not_allowed",
                "Метод " + ex.getMethod() + " не поддерживается", request.getRequestURI());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    @ResponseStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
    ApiError unsupportedMediaType(HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.UNSUPPORTED_MEDIA_TYPE.value(), "unsupported_media_type",
                "Неподдерживаемый тип содержимого", request.getRequestURI());
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    ApiError accessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.FORBIDDEN.value(), "forbidden",
                "Доступ запрещён", request.getRequestURI());
    }

    @ExceptionHandler(AuthenticationException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    ApiError authenticationFailed(AuthenticationException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.UNAUTHORIZED.value(), "unauthorized",
                "Требуется аутентификация", request.getRequestURI());
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    ApiError unexpectedError(Exception ex, HttpServletRequest request) {
        log.error("Unhandled error [traceId={}] on {} {}",
                TraceContext.current(), request.getMethod(), request.getRequestURI(), ex);
        return ApiError.of(HttpStatus.INTERNAL_SERVER_ERROR.value(), "internal_error",
                "Внутренняя ошибка сервера", request.getRequestURI());
    }

    @ExceptionHandler(BadCredentialsException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    ApiError badCredentials(BadCredentialsException ex, HttpServletRequest request) {
        // единое сообщение, чтобы не раскрывать, существует ли email
        return ApiError.of(HttpStatus.UNAUTHORIZED.value(), "invalid_credentials",
                "Неверный email или пароль", request.getRequestURI());
    }

    @ExceptionHandler(AccountBlockedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    ApiError blocked(AccountBlockedException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.FORBIDDEN.value(), "account_blocked",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(EmailAlreadyUsedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ApiError emailUsed(EmailAlreadyUsedException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.CONFLICT.value(), "email_already_used",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(PropertyNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ApiError propertyNotFound(PropertyNotFoundException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.NOT_FOUND.value(), "property_not_found",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(PhotoNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ApiError photoNotFound(PhotoNotFoundException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.NOT_FOUND.value(), "photo_not_found",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(PropertyAccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    ApiError propertyAccessDenied(PropertyAccessDeniedException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.FORBIDDEN.value(), "property_access_denied",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(InvalidPropertyStatusException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ApiError invalidPropertyStatus(InvalidPropertyStatusException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.CONFLICT.value(), "invalid_property_status",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(InvalidPhotoException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError invalidPhoto(InvalidPhotoException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.BAD_REQUEST.value(), "invalid_photo",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    ApiError photoTooLarge(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.PAYLOAD_TOO_LARGE.value(), "payload_too_large",
                "Размер загружаемого файла не должен превышать 10 МБ", request.getRequestURI());
    }

    @ExceptionHandler(PhotoStorageException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    ApiError photoStorage(PhotoStorageException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.BAD_GATEWAY.value(), "photo_storage_error",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(InvalidGeoQueryException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError invalidGeoQuery(InvalidGeoQueryException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.BAD_REQUEST.value(), "invalid_geocode_query",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(GeocodeNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ApiError geocodeNotFound(GeocodeNotFoundException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.NOT_FOUND.value(), "geocode_not_found",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(GeocodingProviderException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    ApiError geocodingProvider(GeocodingProviderException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.BAD_GATEWAY.value(), "geocoding_provider_error",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(GeocodingTimeoutException.class)
    @ResponseStatus(HttpStatus.GATEWAY_TIMEOUT)
    ApiError geocodingTimeout(GeocodingTimeoutException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.GATEWAY_TIMEOUT.value(), "geocoding_timeout",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(InvalidRentalInputException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError invalidRentalInput(InvalidRentalInputException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.BAD_REQUEST.value(), "invalid_rental_input",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(InvalidSearchQueryException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError invalidSearchQuery(InvalidSearchQueryException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.BAD_REQUEST.value(), "invalid_search_query",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(InvalidAnalyticsQueryException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError invalidAnalyticsQuery(InvalidAnalyticsQueryException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.BAD_REQUEST.value(), "invalid_analytics_query",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ApplicationNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ApiError applicationNotFound(ApplicationNotFoundException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.NOT_FOUND.value(), "application_not_found",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ChatNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ApiError chatNotFound(ChatNotFoundException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.NOT_FOUND.value(), "chat_not_found",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ApplicationAccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    ApiError applicationAccessDenied(ApplicationAccessDeniedException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.FORBIDDEN.value(), "application_access_denied",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ChatAccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    ApiError chatAccessDenied(ChatAccessDeniedException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.FORBIDDEN.value(), "chat_access_denied",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ActiveApplicationExistsException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ApiError activeApplicationExists(ActiveApplicationExistsException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.CONFLICT.value(), "active_application_exists",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(InvalidApplicationStatusException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ApiError invalidApplicationStatus(InvalidApplicationStatusException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.CONFLICT.value(), "invalid_application_status",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(InvalidApplicationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError invalidApplication(InvalidApplicationException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.BAD_REQUEST.value(), "invalid_application",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(InvalidChatRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError invalidChatRequest(InvalidChatRequestException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.BAD_REQUEST.value(), "invalid_chat_request",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(UserNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ApiError userNotFound(UserNotFoundException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.NOT_FOUND.value(), "user_not_found",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(InvalidAdminOperationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError invalidAdminOperation(InvalidAdminOperationException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.BAD_REQUEST.value(), "invalid_admin_operation",
                ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(InvalidHudCsvException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError invalidHudCsv(InvalidHudCsvException ex, HttpServletRequest request) {
        return new ApiError(java.time.OffsetDateTime.now(), HttpStatus.BAD_REQUEST.value(),
                "invalid_hud_csv", ex.getMessage(), request.getRequestURI(),
                TraceContext.current(), ex.getErrors());
    }

    @ExceptionHandler(HudImportException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    ApiError hudImportFailed(HudImportException ex, HttpServletRequest request) {
        return ApiError.of(HttpStatus.INTERNAL_SERVER_ERROR.value(), "hud_import_failed",
                "Failed to import HUD data", request.getRequestURI());
    }
}
