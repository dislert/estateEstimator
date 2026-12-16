package com.example.estateestimator.application.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ApplicationCreateRequest(
        @NotNull(message = "propertyId is required")
        UUID propertyId,

        @NotBlank(message = "Application message is required")
        @Size(max = 5000, message = "Application message must not exceed 5000 characters")
        String message
) {}
