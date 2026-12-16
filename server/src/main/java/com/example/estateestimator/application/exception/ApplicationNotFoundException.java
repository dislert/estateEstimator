package com.example.estateestimator.application.exception;

/** Заявка не найдена (HTTP 404). */
public class ApplicationNotFoundException extends RuntimeException {
    public ApplicationNotFoundException() {
        super("Application not found");
    }
}
