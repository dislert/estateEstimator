package com.example.estateestimator.yield.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Component;

/** Чистая формула: Y = R × 12 / P × 100, где R — месячная аренда, P — цена объекта. */
@Component
public class GrossYieldCalculator {

    private static final BigDecimal MONTHS = BigDecimal.valueOf(12);
    private static final BigDecimal PERCENT = BigDecimal.valueOf(100);

    public BigDecimal calculate(BigDecimal monthlyRent, BigDecimal price) {
        if (monthlyRent == null || monthlyRent.signum() <= 0) {
            throw new IllegalArgumentException("Monthly rent must be positive");
        }
        if (price == null || price.signum() <= 0) {
            throw new IllegalArgumentException("Price must be positive");
        }
        return monthlyRent
                .multiply(MONTHS)
                .multiply(PERCENT)
                .divide(price, 2, RoundingMode.HALF_UP);
    }

    public BigDecimal annualRent(BigDecimal monthlyRent) {
        if (monthlyRent == null || monthlyRent.signum() <= 0) {
            throw new IllegalArgumentException("Monthly rent must be positive");
        }
        return monthlyRent.multiply(MONTHS).setScale(2, RoundingMode.HALF_UP);
    }
}
