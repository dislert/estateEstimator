package com.example.estateestimator.storage;

/** Ошибка файлового хранилища (HTTP 502). */
public class PhotoStorageException extends RuntimeException {
    public PhotoStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
