package com.example.estateestimator.application.exception;

/** Некорректные данные заявки (HTTP 400). */
public class InvalidApplicationException extends RuntimeException {
    public InvalidApplicationException(String message) {
        super(message);
    }
}
