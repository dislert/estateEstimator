package com.example.estateestimator.application.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import com.example.estateestimator.application.entity.ApplicationStatus;
import com.example.estateestimator.application.entity.PropertyApplication;
import com.example.estateestimator.property.entity.Property;

public record ApplicationResponse(
        UUID id,
        UUID propertyId,
        String propertyTitle,
        BigDecimal price,
        String currency,
        UUID buyerId,
        UUID ownerId,
        UUID chatId,
        String message,
        ApplicationStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static ApplicationResponse from(PropertyApplication application, Property property) {
        return new ApplicationResponse(
                application.getId(),
                application.getPropertyId(),
                property.getTitle(),
                property.getPrice(),
                property.getCurrency(),
                application.getBuyerId(),
                application.getOwnerId(),
                application.getChatId(),
                application.getMessage(),
                application.getStatus(),
                application.getCreatedAt(),
                application.getUpdatedAt());
    }
}
