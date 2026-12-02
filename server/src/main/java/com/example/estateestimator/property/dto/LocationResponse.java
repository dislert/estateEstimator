package com.example.estateestimator.property.dto;

import java.math.BigDecimal;

import com.example.estateestimator.property.entity.PropertyLocation;

public record LocationResponse(
        String zipCode,
        String country,
        String region,
        String city,
        String street,
        String houseNumber,
        BigDecimal latitude,
        BigDecimal longitude,
        boolean manuallyEntered
) {
    public static LocationResponse from(PropertyLocation location) {
        return new LocationResponse(
                location.getZipCode(),
                location.getCountry(),
                location.getRegion(),
                location.getCity(),
                location.getStreet(),
                location.getHouseNumber(),
                location.getLatitude(),
                location.getLongitude(),
                location.isManuallyEntered());
    }
}
