package com.example.estateestimator.chat.exception;

/** Диалог не найден (HTTP 404). */
public class ChatNotFoundException extends RuntimeException {
    public ChatNotFoundException() {
        super("Chat not found");
    }
}
