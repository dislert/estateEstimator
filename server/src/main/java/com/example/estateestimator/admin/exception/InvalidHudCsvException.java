package com.example.estateestimator.admin.exception;

import java.util.Map;

/** Ошибки разбора/валидации HUD CSV (HTTP 400). */
public class InvalidHudCsvException extends RuntimeException {

    private final Map<String, String> errors;

    public InvalidHudCsvException(String message, Map<String, String> errors) {
        super(message);
        this.errors = errors;
    }

    public Map<String, String> getErrors() {
        return errors;
    }
}
