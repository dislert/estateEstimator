package com.example.estateestimator.property.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.example.estateestimator.property.entity.Property;
import com.example.estateestimator.property.entity.PropertyLocation;
import com.example.estateestimator.property.entity.PropertyPhoto;
import com.example.estateestimator.property.entity.PropertyStatus;

public record PropertyResponse(
        UUID id,
        UUID ownerId,
        String title,
        String description,
        BigDecimal price,
        String currency,
        String propertyType,
        BigDecimal area,
        Integer rooms,
        Integer bedrooms,
        PropertyStatus status,
        LocationResponse location,
        List<PhotoResponse> photos,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static PropertyResponse from(Property property, PropertyLocation location,
                                        List<PropertyPhoto> photos) {
        return new PropertyResponse(
                property.getId(),
                property.getOwnerId(),
                property.getTitle(),
                property.getDescription(),
                property.getPrice(),
                property.getCurrency(),
                property.getPropertyType(),
                property.getArea(),
                property.getRooms(),
                property.getBedrooms(),
                property.getStatus(),
                LocationResponse.from(location),
                photos.stream().map(PhotoResponse::from).toList(),
                property.getCreatedAt(),
                property.getUpdatedAt());
    }
}
