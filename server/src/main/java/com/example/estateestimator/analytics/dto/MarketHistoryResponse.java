package com.example.estateestimator.analytics.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record MarketHistoryResponse(
        String territoryLevel,
        String zipCode,
        String regionCode,
        String metricName,
        LocalDate from,
        LocalDate to,
        List<MarketHistoryPoint> points,
        LocalDateTime generatedAt
) {}
