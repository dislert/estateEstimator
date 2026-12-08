package com.example.estateestimator.geo.exception;

/** Photon недоступен или вернул ошибку (HTTP 502). */
public class GeocodingProviderException extends RuntimeException {
    public GeocodingProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
