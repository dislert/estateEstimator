package com.example.estateestimator.chat.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record ReadReceiptResponse(
        UUID chatId,
        int markedCount,
        LocalDateTime readAt
) {}
