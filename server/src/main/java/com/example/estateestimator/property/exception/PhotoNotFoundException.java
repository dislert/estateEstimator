package com.example.estateestimator.property.exception;

/** Фотография не найдена (HTTP 404). */
public class PhotoNotFoundException extends RuntimeException {
    public PhotoNotFoundException() {
        super("Фотография не найдена");
    }
}
