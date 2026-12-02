package com.example.estateestimator.property.entity;

import java.util.Arrays;

import com.fasterxml.jackson.annotation.JsonValue;

/** Статус объявления. В БД хранится в нижнем регистре. */
public enum PropertyStatus {
    DRAFT("draft"),
    PUBLISHED("published"),
    ARCHIVED("archived");

    private final String value;

    PropertyStatus(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }

    public static PropertyStatus fromValue(String value) {
        return Arrays.stream(values())
                .filter(status -> status.value.equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Неизвестный статус объявления: " + value));
    }
}
