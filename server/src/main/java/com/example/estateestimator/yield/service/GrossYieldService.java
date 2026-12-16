package com.example.estateestimator.yield.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.example.estateestimator.rental.dto.RentalEstimateResponse;
import com.example.estateestimator.rental.dto.RentalEstimateStatus;
import com.example.estateestimator.rental.dto.RentalInput;
import com.example.estateestimator.rental.service.RentalEstimateService;
import com.example.estateestimator.yield.dto.GrossYieldResponse;
import com.example.estateestimator.yield.dto.GrossYieldStatus;

/**
 * Считает валовую годовую доходность по текущей цене объекта и HUD-оценке аренды.
 * Все причины отсутствия данных возвращаются как no_data, без подстановки нуля.
 */
@Service
public class GrossYieldService {

    public static final String METHODOLOGY = "Y = R × 12 / P × 100";
    private static final String HUD_CURRENCY = "USD";

    private final RentalEstimateService rentalEstimateService;
    private final GrossYieldCalculator calculator;

    public GrossYieldService(RentalEstimateService rentalEstimateService, GrossYieldCalculator calculator) {
        this.rentalEstimateService = rentalEstimateService;
        this.calculator = calculator;
    }

    public GrossYieldResponse estimate(UUID propertyId,
                                       BigDecimal price,
                                       String priceCurrency,
                                       String priceSource,
                                       LocalDateTime priceUpdatedAt,
                                       RentalInput rentalInput) {
        String currency = normalizeCurrency(priceCurrency);

        if (price == null) {
            return noData(propertyId, null, currency, priceSource, priceUpdatedAt,
                    "price_missing", "Property price is missing.", null);
        }
        if (price.signum() <= 0) {
            return noData(propertyId, price, currency, priceSource, priceUpdatedAt,
                    "price_not_positive", "Property price must be positive.", null);
        }
        if (!HUD_CURRENCY.equals(currency)) {
            return noData(propertyId, price, currency, priceSource, priceUpdatedAt,
                    "currency_mismatch",
                    "HUD rental estimate is available only in USD; property price currency is " + currency + ".",
                    null);
        }

        RentalInput usdInput = new RentalInput(
                rentalInput.propertyId(),
                rentalInput.zipCode(),
                rentalInput.countryCode(),
                HUD_CURRENCY,
                rentalInput.area(),
                rentalInput.bedrooms());

        RentalEstimateResponse rental = rentalEstimateService.estimate(usdInput);
        if (rental.status() != RentalEstimateStatus.AVAILABLE || rental.estimatedMonthlyRent() == null) {
            return noData(propertyId, price, currency, priceSource, priceUpdatedAt,
                    "rental_estimate_unavailable",
                    "Monthly rental estimate is not available for this property.",
                    rental);
        }
        if (!currency.equalsIgnoreCase(rental.currency())) {
            return noData(propertyId, price, currency, priceSource, priceUpdatedAt,
                    "currency_mismatch",
                    "Property price currency does not match rental estimate currency.",
                    rental);
        }

        BigDecimal annualRent = calculator.annualRent(rental.estimatedMonthlyRent());
        BigDecimal grossYield = calculator.calculate(rental.estimatedMonthlyRent(), price);

        return new GrossYieldResponse(
                propertyId,
                GrossYieldStatus.AVAILABLE,
                null,
                null,
                price,
                currency,
                priceSource,
                priceUpdatedAt,
                rental.estimatedMonthlyRent(),
                rental.currency(),
                annualRent,
                grossYield,
                null,
                rental.source(),
                rental.dataLoadedAt(),
                rental.fiscalYear(),
                METHODOLOGY,
                LocalDateTime.now());
    }

    private static GrossYieldResponse noData(UUID propertyId,
                                             BigDecimal price,
                                             String priceCurrency,
                                             String priceSource,
                                             LocalDateTime priceUpdatedAt,
                                             String reason,
                                             String message,
                                             RentalEstimateResponse rental) {
        return new GrossYieldResponse(
                propertyId,
                GrossYieldStatus.NO_DATA,
                reason,
                message,
                price,
                priceCurrency,
                priceSource,
                priceUpdatedAt,
                rental == null ? null : rental.estimatedMonthlyRent(),
                rental == null ? null : rental.currency(),
                null,
                null,
                rental == null ? null : rental.reason(),
                rental == null ? null : rental.source(),
                rental == null ? null : rental.dataLoadedAt(),
                rental == null ? null : rental.fiscalYear(),
                METHODOLOGY,
                LocalDateTime.now());
    }

    private static String normalizeCurrency(String currency) {
        return currency == null || currency.isBlank()
                ? HUD_CURRENCY
                : currency.trim().toUpperCase(Locale.ROOT);
    }
}
