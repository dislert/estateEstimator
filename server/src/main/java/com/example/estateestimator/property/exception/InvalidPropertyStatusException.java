package com.example.estateestimator.property.exception;

/** Недопустимый переход статуса объявления (HTTP 409). */
public class InvalidPropertyStatusException extends RuntimeException {
    public InvalidPropertyStatusException(String message) {
        super(message);
    }
}
