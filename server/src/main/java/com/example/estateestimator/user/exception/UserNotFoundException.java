package com.example.estateestimator.user.exception;

/** Пользователь не найден (HTTP 404). */
public class UserNotFoundException extends RuntimeException {
    public UserNotFoundException() {
        super("User not found");
    }
}
