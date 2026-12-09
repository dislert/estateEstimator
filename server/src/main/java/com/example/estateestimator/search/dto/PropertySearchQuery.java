package com.example.estateestimator.search.dto;

import java.math.BigDecimal;

/** Комбинируемые фильтры поиска. null означает «фильтр не задан». */
public record PropertySearchQuery(
        String country,
        String region,
        String city,
        String zipCode,
        String propertyType,
        String currency,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        BigDecimal minArea,
        BigDecimal maxArea,
        Integer minRooms,
        Integer maxRooms,
        Integer minBedrooms,
        Integer maxBedrooms,
        Double latitude,
        Double longitude,
        Double radiusKm,
        int page,
        int size,
        SearchSort sort
) {
    public boolean hasGeoFilter() {
        return latitude != null && longitude != null && radiusKm != null;
    }
}
