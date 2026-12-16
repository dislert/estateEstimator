package com.example.estateestimator.yield.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import com.example.estateestimator.rental.dto.RentalSource;

public record GrossYieldResponse(
        UUID propertyId,
        GrossYieldStatus status,
        String reason,
        String message,
        BigDecimal price,
        String priceCurrency,
        String priceSource,
        LocalDateTime priceUpdatedAt,
        BigDecimal estimatedMonthlyRent,
        String rentalCurrency,
        BigDecimal grossAnnualRent,
        BigDecimal grossAnnualYieldPercent,
        String rentalReason,
        RentalSource rentalSource,
        LocalDateTime rentalDataLoadedAt,
        Integer rentalFiscalYear,
        String methodology,
        LocalDateTime calculatedAt
) {}
