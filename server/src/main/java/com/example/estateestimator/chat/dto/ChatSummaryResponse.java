package com.example.estateestimator.chat.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record ChatSummaryResponse(
        UUID id,
        UUID propertyId,
        String propertyTitle,
        String propertyPhotoUrl,
        UUID buyerId,
        UUID ownerId,
        LocalDateTime createdAt,
        MessageDto lastMessage,
        long unreadCount
) {}
