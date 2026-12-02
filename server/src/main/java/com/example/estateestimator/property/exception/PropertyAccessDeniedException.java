package com.example.estateestimator.property.exception;

/** Нет прав на объявление (HTTP 403). */
public class PropertyAccessDeniedException extends RuntimeException {
    public PropertyAccessDeniedException() {
        super("Нет доступа к объявлению");
    }
}
