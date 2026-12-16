package com.example.estateestimator.application.exception;

/** Недопустимый переход статуса заявки (HTTP 409). */
public class InvalidApplicationStatusException extends RuntimeException {
    public InvalidApplicationStatusException(String message) {
        super(message);
    }
}
