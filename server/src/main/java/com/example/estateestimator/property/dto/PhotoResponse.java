package com.example.estateestimator.property.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.example.estateestimator.property.entity.PropertyPhoto;

public record PhotoResponse(
        UUID id,
        String url,
        int sortOrder,
        LocalDateTime createdAt
) {
    public static PhotoResponse from(PropertyPhoto photo) {
        return new PhotoResponse(
                photo.getId(),
                photo.getFileUrl(),
                photo.getSortOrder(),
                photo.getCreatedAt());
    }
}
