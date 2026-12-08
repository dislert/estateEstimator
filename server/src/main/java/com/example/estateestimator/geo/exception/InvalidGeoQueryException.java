package com.example.estateestimator.geo.exception;

/** Некорректные параметры геокодирования (HTTP 400). */
public class InvalidGeoQueryException extends RuntimeException {
    public InvalidGeoQueryException(String message) {
        super(message);
    }
}
