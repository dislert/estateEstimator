package com.example.estateestimator.chat.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record ChatResponse(
        UUID id,
        UUID propertyId,
        UUID buyerId,
        UUID ownerId,
        LocalDateTime createdAt,
        long unreadCount
) {}
