package com.example.estateestimator.rental.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** История оценочной аренды по фискальным годам HUD. */
public record RentalHistoryResponse(
        UUID propertyId,
        String zipCode,
        String countryCode,
        String currency,
        BigDecimal area,
        int bedrooms,
        Integer fromYear,
        Integer toYear,
        String reason,
        String message,
        List<RentalHistoryPoint> points,
        String methodology,
        LocalDateTime generatedAt
) {}
