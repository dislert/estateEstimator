package com.example.estateestimator.rental.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Точка исторической HUD-оценки аренды. period — fiscalYear. */
public record RentalHistoryPoint(
        int fiscalYear,
        RentalEstimateStatus status,
        String reason,
        BigDecimal estimatedMonthlyRent,
        BigDecimal hudBaseRate,
        BigDecimal hudBedroomRate,
        BigDecimal areaCoefficient,
        BigDecimal roomsCoefficient,
        Integer referenceArea,
        RentalSource source,
        LocalDateTime dataLoadedAt,
        String methodology
) {}
