package com.example.estateestimator.geo.exception;

/** Photon не нашёл адрес (HTTP 404). */
public class GeocodeNotFoundException extends RuntimeException {
    public GeocodeNotFoundException() {
        super("Адрес не найден");
    }
}
