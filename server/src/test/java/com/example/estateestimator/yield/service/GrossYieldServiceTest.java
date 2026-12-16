package com.example.estateestimator.yield.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.example.estateestimator.rental.dto.RentalEstimateResponse;
import com.example.estateestimator.rental.dto.RentalEstimateStatus;
import com.example.estateestimator.rental.dto.RentalInput;
import com.example.estateestimator.rental.entity.DataSource;
import com.example.estateestimator.rental.entity.HudMarketData;
import com.example.estateestimator.rental.service.RentalCalculator;
import com.example.estateestimator.rental.service.RentalEstimateService;
import com.example.estateestimator.yield.dto.GrossYieldResponse;
import com.example.estateestimator.yield.dto.GrossYieldStatus;

class GrossYieldServiceTest {

    private static final UUID PROPERTY_ID = UUID.randomUUID();

    private RentalEstimateService rentalService;
    private GrossYieldService service;
    private RentalInput rentalInput;

    @BeforeEach
    void setUp() {
        rentalService = mock(RentalEstimateService.class);
        service = new GrossYieldService(rentalService, new GrossYieldCalculator());
        rentalInput = new RentalInput(PROPERTY_ID, "23220", "US", "USD", new BigDecimal("75"), 2);
    }

    private RentalEstimateResponse availableRental(String currency) {
        DataSource source = new DataSource(1, "HUD_FMR", "HUD Fair Market Rents", "public domain");
        HudMarketData base = new HudMarketData("23220", 2, new BigDecimal("1250.00"), 2026,
                source, LocalDateTime.of(2026, 10, 1, 10, 0));
        RentalCalculator.Calculation calculation = new RentalCalculator().calculate(
                new BigDecimal("1250.00"), new BigDecimal("1250.00"), new BigDecimal("75"), 2);
        RentalInput input = new RentalInput(PROPERTY_ID, "23220", "US", currency,
                new BigDecimal("75"), 2);
        return RentalEstimateResponse.available(input, calculation, base);
    }

    @Test
    void returnsAvailableYieldWithRentalSourceAndPriceMetadata() {
        when(rentalService.estimate(any())).thenReturn(availableRental("USD"));
        LocalDateTime priceUpdatedAt = LocalDateTime.of(2026, 12, 1, 12, 0);

        GrossYieldResponse response = service.estimate(
                PROPERTY_ID, new BigDecimal("250000.00"), "USD", "property_listing",
                priceUpdatedAt, rentalInput);

        assertThat(response.status()).isEqualTo(GrossYieldStatus.AVAILABLE);
        assertThat(response.grossAnnualYieldPercent()).isEqualByComparingTo("6.00");
        assertThat(response.grossAnnualRent()).isEqualByComparingTo("15000.00");
        assertThat(response.estimatedMonthlyRent()).isEqualByComparingTo("1250.00");
        assertThat(response.priceCurrency()).isEqualTo("USD");
        assertThat(response.priceSource()).isEqualTo("property_listing");
        assertThat(response.priceUpdatedAt()).isEqualTo(priceUpdatedAt);
        assertThat(response.rentalSource().code()).isEqualTo("HUD_FMR");
        assertThat(response.rentalDataLoadedAt()).isEqualTo(LocalDateTime.of(2026, 10, 1, 10, 0));
        assertThat(response.rentalFiscalYear()).isEqualTo(2026);
        assertThat(response.methodology()).isEqualTo("Y = R × 12 / P × 100");
    }

    @Test
    void returnsNoDataWhenPriceIsMissing() {
        GrossYieldResponse response = service.estimate(
                PROPERTY_ID, null, "USD", "property_listing", null, rentalInput);

        assertThat(response.status()).isEqualTo(GrossYieldStatus.NO_DATA);
        assertThat(response.reason()).isEqualTo("price_missing");
        assertThat(response.grossAnnualYieldPercent()).isNull();
        verifyNoInteractions(rentalService);
    }

    @Test
    void returnsNoDataWhenPriceIsZeroOrNegative() {
        GrossYieldResponse zero = service.estimate(
                PROPERTY_ID, BigDecimal.ZERO, "USD", "property_listing", null, rentalInput);
        GrossYieldResponse negative = service.estimate(
                PROPERTY_ID, new BigDecimal("-1"), "USD", "property_listing", null, rentalInput);

        assertThat(zero.status()).isEqualTo(GrossYieldStatus.NO_DATA);
        assertThat(zero.reason()).isEqualTo("price_not_positive");
        assertThat(negative.status()).isEqualTo(GrossYieldStatus.NO_DATA);
        assertThat(negative.reason()).isEqualTo("price_not_positive");
        verifyNoInteractions(rentalService);
    }

    @Test
    void returnsNoDataForCurrencyMismatchBeforeRentalLookup() {
        GrossYieldResponse response = service.estimate(
                PROPERTY_ID, new BigDecimal("250000.00"), "EUR", "property_listing",
                null, rentalInput);

        assertThat(response.status()).isEqualTo(GrossYieldStatus.NO_DATA);
        assertThat(response.reason()).isEqualTo("currency_mismatch");
        assertThat(response.grossAnnualYieldPercent()).isNull();
        verifyNoInteractions(rentalService);
    }

    @Test
    void returnsNoDataWhenRentalEstimateIsUnavailable() {
        when(rentalService.estimate(any())).thenReturn(
                RentalEstimateResponse.noData(rentalInput, "hud_base_rate_missing",
                        "HUD 2BR base rate is not available for this ZIP code."));

        GrossYieldResponse response = service.estimate(
                PROPERTY_ID, new BigDecimal("250000.00"), "USD", "property_listing",
                null, rentalInput);

        assertThat(response.status()).isEqualTo(GrossYieldStatus.NO_DATA);
        assertThat(response.reason()).isEqualTo("rental_estimate_unavailable");
        assertThat(response.rentalReason()).isEqualTo("hud_base_rate_missing");
        assertThat(response.grossAnnualYieldPercent()).isNull();
    }

    @Test
    void returnsNoDataWhenRentalCurrencyDoesNotMatchPriceCurrency() {
        when(rentalService.estimate(any())).thenReturn(availableRental("EUR"));

        GrossYieldResponse response = service.estimate(
                PROPERTY_ID, new BigDecimal("250000.00"), "USD", "property_listing",
                null, rentalInput);

        assertThat(response.status()).isEqualTo(GrossYieldStatus.NO_DATA);
        assertThat(response.reason()).isEqualTo("currency_mismatch");
        assertThat(response.grossAnnualYieldPercent()).isNull();
        verify(rentalService).estimate(any());
    }
}
