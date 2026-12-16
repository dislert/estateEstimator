package com.example.estateestimator.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import com.example.estateestimator.property.entity.PropertyStatus;

/** Строка списка объявлений в административной панели. */
public record AdminPropertyResponse(
        UUID id,
        String title,
        PropertyStatus status,
        BigDecimal price,
        String currency,
        String propertyType,
        BigDecimal area,
        Integer rooms,
        Integer bedrooms,
        UUID ownerId,
        String ownerEmail,
        String city,
        String zipCode,
        String photoUrl,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}
