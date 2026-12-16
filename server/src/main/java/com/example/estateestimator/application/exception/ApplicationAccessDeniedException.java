package com.example.estateestimator.application.exception;

/** Пользователь не участник заявки либо не имеет права на действие (HTTP 403). */
public class ApplicationAccessDeniedException extends RuntimeException {
    public ApplicationAccessDeniedException() {
        super("You do not have access to this application");
    }
}
