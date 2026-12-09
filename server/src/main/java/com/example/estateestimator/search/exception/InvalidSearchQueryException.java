package com.example.estateestimator.search.exception;

/** Некорректные параметры поиска (HTTP 400). */
public class InvalidSearchQueryException extends RuntimeException {
    public InvalidSearchQueryException(String message) {
        super(message);
    }
}
