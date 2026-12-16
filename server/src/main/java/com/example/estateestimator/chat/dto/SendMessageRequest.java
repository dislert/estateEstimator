package com.example.estateestimator.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SendMessageRequest(
        @NotBlank(message = "Message text is required")
        @Size(max = 5000, message = "Message text must not exceed 5000 characters")
        String text
) {}
