package com.example.estateestimator.admin.exception;

/** Недопустимая административная операция (HTTP 400). */
public class InvalidAdminOperationException extends RuntimeException {
    public InvalidAdminOperationException(String message) {
        super(message);
    }
}
