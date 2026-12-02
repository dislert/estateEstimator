package com.example.estateestimator.storage;

/** Некорректный файл фотографии (HTTP 400). */
public class InvalidPhotoException extends RuntimeException {
    public InvalidPhotoException(String message) {
        super(message);
    }
}
