package com.example.estateestimator.search.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Публичная карточка результата поиска. */
public record PropertySearchItem(
        UUID id,
        String title,
        BigDecimal price,
        String currency,
        String propertyType,
        BigDecimal area,
        Integer rooms,
        Integer bedrooms,
        String country,
        String region,
        String city,
        String zipCode,
        BigDecimal latitude,
        BigDecimal longitude,
        Double distanceMeters,
        LocalDateTime createdAt,
        String photoUrl
) {}
