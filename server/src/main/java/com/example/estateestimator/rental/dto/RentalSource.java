package com.example.estateestimator.rental.dto;

import com.example.estateestimator.rental.entity.DataSource;

public record RentalSource(
        String code,
        String name,
        String license
) {
    public static RentalSource from(DataSource source) {
        return new RentalSource(source.getCode(), source.getName(), source.getLicense());
    }
}
