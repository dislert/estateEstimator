package com.example.estateestimator.rental.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.example.estateestimator.rental.exception.InvalidRentalInputException;

/**
 * Чистая расчётная логика, изолированная от JPA, HTTP и свойств объявления.
 * Формула: HUD_2BR × (area / referenceArea)^0.7 × (HUD_bedrooms / HUD_2BR).
 */
@Component
public class RentalCalculator {

    public static final double AREA_EXPONENT = 0.7;
    public static final int HUD_BASE_BEDROOMS = 2;

    /**
     * Эталонные площади из ТЗ: 1BR — 50, 2BR — 75, 3BR — 95 м².
     * Для 4BR использовано продолжение методики — 115 м².
     */
    public static final Map<Integer, Integer> REFERENCE_AREAS = Map.of(
            1, 50,
            2, 75,
            3, 95,
            4, 115);

    private static final int COEFFICIENT_SCALE = 6;
    private static final int MONEY_SCALE = 2;

    public Calculation calculate(BigDecimal hudBaseRate, BigDecimal hudBedroomRate,
                                 BigDecimal area, int bedrooms) {
        if (hudBaseRate == null || hudBaseRate.signum() <= 0) {
            throw new InvalidRentalInputException("HUD base rate must be positive");
        }
        if (hudBedroomRate == null || hudBedroomRate.signum() <= 0) {
            throw new InvalidRentalInputException("HUD bedroom rate must be positive");
        }
        if (area == null || area.signum() <= 0) {
            throw new InvalidRentalInputException("Area must be positive");
        }

        Integer referenceArea = REFERENCE_AREAS.get(bedrooms);
        if (referenceArea == null) {
            throw new InvalidRentalInputException("Bedrooms must be between 1 and 4");
        }

        BigDecimal areaCoefficient = BigDecimal
                .valueOf(Math.pow(area.doubleValue() / referenceArea.doubleValue(), AREA_EXPONENT))
                .setScale(COEFFICIENT_SCALE, RoundingMode.HALF_UP);
        BigDecimal roomsCoefficient = hudBedroomRate
                .divide(hudBaseRate, COEFFICIENT_SCALE, RoundingMode.HALF_UP);
        BigDecimal estimatedMonthlyRent = hudBaseRate
                .multiply(roomsCoefficient)
                .multiply(areaCoefficient)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        return new Calculation(
                hudBaseRate,
                hudBedroomRate,
                areaCoefficient,
                roomsCoefficient,
                referenceArea,
                estimatedMonthlyRent);
    }

    public record Calculation(
            BigDecimal hudBaseRate,
            BigDecimal hudBedroomRate,
            BigDecimal areaCoefficient,
            BigDecimal roomsCoefficient,
            int referenceArea,
            BigDecimal estimatedMonthlyRent
    ) {}
}
