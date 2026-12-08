package com.example.estateestimator.rental.service;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.estateestimator.rental.dto.RentalEstimateResponse;
import com.example.estateestimator.rental.dto.RentalInput;
import com.example.estateestimator.rental.entity.HudMarketData;
import com.example.estateestimator.rental.exception.InvalidRentalInputException;
import com.example.estateestimator.rental.repository.HudMarketDataRepository;

/**
 * Загружает HUD-ставки и формирует результат расчёта.
 * Отсутствие данных не является ошибкой 500 и не подменяется нулём:
 * возвращается status=no_data с причиной.
 */
@Service
public class RentalEstimateService {

    private final HudMarketDataRepository hudRates;
    private final RentalCalculator calculator;

    public RentalEstimateService(HudMarketDataRepository hudRates, RentalCalculator calculator) {
        this.hudRates = hudRates;
        this.calculator = calculator;
    }

    @Transactional(readOnly = true)
    public RentalEstimateResponse estimate(RentalInput input) {
        RentalInput normalized = normalize(input);

        if (!"US".equals(normalized.countryCode())) {
            return RentalEstimateResponse.noData(normalized, "unsupported_country",
                    "Rental estimates based on HUD are available only for United States properties.");
        }
        if (!"USD".equals(normalized.currency())) {
            return RentalEstimateResponse.noData(normalized, "unsupported_currency",
                    "HUD-based rental estimates are available only in USD.");
        }

        List<HudMarketData> rates = hudRates.findLatestByZipCode(normalized.zipCode());
        if (rates.isEmpty()) {
            return RentalEstimateResponse.noData(normalized, "hud_data_missing",
                    "HUD Fair Market Rent data is not available for this ZIP code.");
        }

        HudMarketData baseRate = rates.stream()
                .filter(rate -> rate.getBedrooms() == RentalCalculator.HUD_BASE_BEDROOMS)
                .findFirst()
                .orElse(null);
        if (baseRate == null || !positive(baseRate)) {
            return RentalEstimateResponse.noData(normalized, "hud_base_rate_missing",
                    "HUD 2BR base rate is not available for this ZIP code.");
        }

        HudMarketData bedroomRate = rates.stream()
                .filter(rate -> rate.getBedrooms() == normalized.bedrooms())
                .findFirst()
                .orElse(null);
        if (bedroomRate == null || !positive(bedroomRate)) {
            return RentalEstimateResponse.noData(normalized, "hud_bedroom_rate_missing",
                    "HUD rate for the requested number of bedrooms is not available for this ZIP code.");
        }

        RentalCalculator.Calculation calculation = calculator.calculate(
                baseRate.getMedianRent(),
                bedroomRate.getMedianRent(),
                normalized.area(),
                normalized.bedrooms());

        return RentalEstimateResponse.available(normalized, calculation, baseRate);
    }

    private static RentalInput normalize(RentalInput input) {
        if (input == null) {
            throw new InvalidRentalInputException("Rental input is required");
        }
        if (input.zipCode() == null || input.zipCode().isBlank()) {
            throw new InvalidRentalInputException("ZIP code is required");
        }
        if (input.area() == null || input.area().signum() <= 0) {
            throw new InvalidRentalInputException("Area must be positive");
        }
        if (input.bedrooms() < 1 || input.bedrooms() > 4) {
            throw new InvalidRentalInputException("Bedrooms must be between 1 and 4");
        }

        String countryCode = input.countryCode() == null || input.countryCode().isBlank()
                ? "US"
                : input.countryCode().trim().toUpperCase(Locale.ROOT);
        String currency = input.currency() == null || input.currency().isBlank()
                ? "USD"
                : input.currency().trim().toUpperCase(Locale.ROOT);

        return new RentalInput(
                input.propertyId(),
                input.zipCode().trim(),
                countryCode,
                currency,
                input.area(),
                input.bedrooms());
    }

    private static boolean positive(HudMarketData rate) {
        return rate.getMedianRent() != null && rate.getMedianRent().signum() > 0;
    }
}
