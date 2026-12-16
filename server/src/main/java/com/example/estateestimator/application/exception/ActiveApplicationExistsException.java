package com.example.estateestimator.application.exception;

/** Активная заявка покупателя по объекту уже существует (HTTP 409). */
public class ActiveApplicationExistsException extends RuntimeException {
    public ActiveApplicationExistsException(java.util.UUID existingId) {
        super("Active application already exists: " + existingId);
    }
}
