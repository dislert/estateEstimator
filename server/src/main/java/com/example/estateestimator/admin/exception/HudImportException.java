package com.example.estateestimator.admin.exception;

/** Ошибка сохранения HUD-данных (HTTP 500). */
public class HudImportException extends RuntimeException {
    public HudImportException(String message, Throwable cause) {
        super(message, cause);
    }
}
