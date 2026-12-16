package com.example.estateestimator.application.entity;

import java.util.Arrays;

import com.fasterxml.jackson.annotation.JsonValue;

public enum ApplicationStatus {
    NEW("new"),
    IN_PROGRESS("in_progress"),
    CLOSED("closed"),
    REJECTED("rejected"),
    CANCELLED("cancelled");

    private final String value;

    ApplicationStatus(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }

    public static ApplicationStatus fromValue(String value) {
        return Arrays.stream(values())
                .filter(status -> status.value.equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown application status: " + value));
    }
}
