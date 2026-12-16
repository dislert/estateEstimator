package com.example.estateestimator.yield.dto;

import com.fasterxml.jackson.annotation.JsonValue;

public enum GrossYieldStatus {
    AVAILABLE("available"),
    NO_DATA("no_data");

    private final String value;

    GrossYieldStatus(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }
}
