package com.example.estateestimator.property.exception;

/** Объявление не найдено (HTTP 404). */
public class PropertyNotFoundException extends RuntimeException {
    public PropertyNotFoundException() {
        super("Объявление не найдено");
    }
}
