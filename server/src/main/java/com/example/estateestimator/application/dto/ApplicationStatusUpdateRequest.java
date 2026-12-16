package com.example.estateestimator.application.dto;

import jakarta.validation.constraints.NotBlank;

public record ApplicationStatusUpdateRequest(
        @NotBlank(message = "status is required")
        String status
) {}
