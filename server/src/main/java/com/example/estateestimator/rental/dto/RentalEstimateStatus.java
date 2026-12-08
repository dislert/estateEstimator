package com.example.estateestimator.rental.dto;

import com.fasterxml.jackson.annotation.JsonValue;

public enum RentalEstimateStatus {
    AVAILABLE("available"),
    NO_DATA("no_data");

    private final String value;

    RentalEstimateStatus(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }
}
