package com.example.estateestimator.application.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.example.estateestimator.application.entity.ApplicationStatus;

public record ApplicationStatusResponse(
        UUID id,
        ApplicationStatus status,
        LocalDateTime updatedAt
) {}
