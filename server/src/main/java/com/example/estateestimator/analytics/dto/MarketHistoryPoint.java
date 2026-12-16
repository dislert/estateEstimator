package com.example.estateestimator.analytics.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.example.estateestimator.rental.dto.RentalSource;

/** Точка исторического показателя: период, значение, источник и дата загрузки. */
public record MarketHistoryPoint(
        String metricName,
        String territoryLevel,
        String zipCode,
        String regionCode,
        LocalDate periodDate,
        BigDecimal value,
        RentalSource source,
        LocalDateTime dataLoadedAt
) {}
