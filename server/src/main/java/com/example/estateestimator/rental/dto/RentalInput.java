package com.example.estateestimator.rental.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** Входные характеристики для расчёта. propertyId заполняется для расчёта по объявлению. */
public record RentalInput(
        UUID propertyId,
        String zipCode,
        String countryCode,
        String currency,
        BigDecimal area,
        int bedrooms
) {}
