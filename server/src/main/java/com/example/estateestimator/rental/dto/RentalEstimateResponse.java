package com.example.estateestimator.rental.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import com.example.estateestimator.rental.entity.HudMarketData;
import com.example.estateestimator.rental.service.RentalCalculator;

/**
 * Ответ расчёта. При отсутствии данных возвращается 200 с status=no_data,
 * estimatedMonthlyRent=null и машинночитаемой причиной reason.
 */
public record RentalEstimateResponse(
        UUID propertyId,
        String zipCode,
        String countryCode,
        String currency,
        BigDecimal area,
        int bedrooms,
        RentalEstimateStatus status,
        String reason,
        String message,
        BigDecimal estimatedMonthlyRent,
        BigDecimal hudBaseRate,
        BigDecimal hudBedroomRate,
        BigDecimal areaCoefficient,
        BigDecimal roomsCoefficient,
        Integer referenceArea,
        Integer fiscalYear,
        RentalSource source,
        LocalDateTime dataLoadedAt,
        String methodology,
        LocalDateTime calculatedAt
) {
    public static final String METHODOLOGY =
            "HUD FMR 2BR × (area / referenceArea)^0.7 × (HUD FMR bedrooms / HUD FMR 2BR)";

    public static RentalEstimateResponse available(RentalInput input, RentalCalculator.Calculation calculation,
                                                   HudMarketData baseRate) {
        return new RentalEstimateResponse(
                input.propertyId(),
                input.zipCode(),
                input.countryCode(),
                input.currency(),
                input.area(),
                input.bedrooms(),
                RentalEstimateStatus.AVAILABLE,
                null,
                null,
                calculation.estimatedMonthlyRent(),
                calculation.hudBaseRate(),
                calculation.hudBedroomRate(),
                calculation.areaCoefficient(),
                calculation.roomsCoefficient(),
                calculation.referenceArea(),
                baseRate.getFiscalYear(),
                RentalSource.from(baseRate.getSource()),
                baseRate.getLoadedAt(),
                METHODOLOGY,
                LocalDateTime.now());
    }

    public static RentalEstimateResponse noData(RentalInput input, String reason, String message) {
        return new RentalEstimateResponse(
                input.propertyId(),
                input.zipCode(),
                input.countryCode(),
                input.currency(),
                input.area(),
                input.bedrooms(),
                RentalEstimateStatus.NO_DATA,
                reason,
                message,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                METHODOLOGY,
                LocalDateTime.now());
    }
}
