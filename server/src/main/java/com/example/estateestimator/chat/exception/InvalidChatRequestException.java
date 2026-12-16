package com.example.estateestimator.chat.exception;

/** Некорректный запрос к чату (HTTP 400). */
public class InvalidChatRequestException extends RuntimeException {
    public InvalidChatRequestException(String message) {
        super(message);
    }
}
