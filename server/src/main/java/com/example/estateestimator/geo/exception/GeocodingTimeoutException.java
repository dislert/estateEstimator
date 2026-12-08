package com.example.estateestimator.geo.exception;

/** Photon не ответил за отведённое время (HTTP 504). */
public class GeocodingTimeoutException extends RuntimeException {
    public GeocodingTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
