package com.example.estateestimator.geo.dto;

/** Нормализованная подсказка Photon для автодополнения адреса. */
public record GeocodeSuggestion(
        String label,
        String normalizedAddress,
        String name,
        String street,
        String houseNumber,
        String city,
        String district,
        String region,
        String zipCode,
        String country,
        String countryCode,
        double latitude,
        double longitude,
        String osmType,
        String osmId
) {}
