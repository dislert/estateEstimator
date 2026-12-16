package com.example.estateestimator.chat.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.example.estateestimator.chat.entity.Message;
import com.fasterxml.jackson.annotation.JsonProperty;

public record MessageDto(
        UUID id,
        UUID chatId,
        UUID senderId,
        String text,
        @JsonProperty("isRead") boolean read,
        LocalDateTime readAt,
        LocalDateTime createdAt
) {
    public static MessageDto from(Message message) {
        return new MessageDto(
                message.getId(),
                message.getChatId(),
                message.getSenderId(),
                message.getText(),
                message.isRead(),
                message.getReadAt(),
                message.getCreatedAt());
    }
}
