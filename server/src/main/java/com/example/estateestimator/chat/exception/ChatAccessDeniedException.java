package com.example.estateestimator.chat.exception;

/** Пользователь не является участником диалога (HTTP 403). */
public class ChatAccessDeniedException extends RuntimeException {
    public ChatAccessDeniedException() {
        super("You are not a participant of this chat");
    }
}
