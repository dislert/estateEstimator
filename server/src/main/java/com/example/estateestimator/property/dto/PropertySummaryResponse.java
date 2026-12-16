package com.example.estateestimator.property.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import com.example.estateestimator.property.entity.Property;
import com.example.estateestimator.property.entity.PropertyStatus;

/** Краткая карточка для списка объявлений владельца. */
public record PropertySummaryResponse(
        UUID id,
        String title,
        PropertyStatus status,
        BigDecimal price,
        String currency,
        String propertyType,
        BigDecimal area,
        Integer rooms,
        Integer bedrooms,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String photoUrl
) {
    public static PropertySummaryResponse from(Property property, String photoUrl) {
        return new PropertySummaryResponse(
                property.getId(),
                property.getTitle(),
                property.getStatus(),
                property.getPrice(),
                property.getCurrency(),
                property.getPropertyType(),
                property.getArea(),
                property.getRooms(),
                property.getBedrooms(),
                property.getCreatedAt(),
                property.getUpdatedAt(),
                photoUrl);
    }
}
