package com.example.estateestimator.analytics.exception;

/** Некорректные параметры запроса исторической аналитики (HTTP 400). */
public class InvalidAnalyticsQueryException extends RuntimeException {
    public InvalidAnalyticsQueryException(String message) {
        super(message);
    }
}
