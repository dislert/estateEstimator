package com.example.estateestimator.rental.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.example.estateestimator.rental.dto.RentalEstimateResponse;
import com.example.estateestimator.rental.dto.RentalEstimateStatus;
import com.example.estateestimator.rental.dto.RentalInput;
import com.example.estateestimator.rental.entity.DataSource;
import com.example.estateestimator.rental.entity.HudMarketData;
import com.example.estateestimator.rental.exception.InvalidRentalInputException;
import com.example.estateestimator.rental.repository.HudMarketDataRepository;

class RentalEstimateServiceTest {

    private HudMarketDataRepository repository;
    private RentalEstimateService service;
    private DataSource hudSource;

    @BeforeEach
    void setUp() {
        repository = mock(HudMarketDataRepository.class);
        service = new RentalEstimateService(repository, new RentalCalculator());
        hudSource = new DataSource(1, "HUD_FMR", "HUD Fair Market Rents", "public domain");
    }

    private List<HudMarketData> hudRates() {
        LocalDateTime loadedAt = LocalDateTime.of(2026, 10, 1, 10, 0);
        return List.of(
                new HudMarketData("23220", 1, new BigDecimal("1050.00"), 2026, hudSource, loadedAt),
                new HudMarketData("23220", 2, new BigDecimal("1250.00"), 2026, hudSource, loadedAt),
                new HudMarketData("23220", 3, new BigDecimal("1600.00"), 2026, hudSource, loadedAt),
                new HudMarketData("23220", 4, new BigDecimal("1900.00"), 2026, hudSource, loadedAt));
    }

    private RentalInput input(int bedrooms) {
        return new RentalInput(null, "23220", "US", "USD", new BigDecimal("75"), bedrooms);
    }

    @Test
    void returnsAvailableEstimateWithSourceMetadata() {
        when(repository.findLatestByZipCode("23220")).thenReturn(hudRates());

        RentalEstimateResponse response = service.estimate(input(2));

        assertThat(response.status()).isEqualTo(RentalEstimateStatus.AVAILABLE);
        assertThat(response.estimatedMonthlyRent()).isEqualByComparingTo("1250.00");
        assertThat(response.hudBaseRate()).isEqualByComparingTo("1250.00");
        assertThat(response.referenceArea()).isEqualTo(75);
        assertThat(response.fiscalYear()).isEqualTo(2026);
        assertThat(response.source().code()).isEqualTo("HUD_FMR");
        assertThat(response.source().license()).isEqualTo("public domain");
        assertThat(response.dataLoadedAt()).isEqualTo(LocalDateTime.of(2026, 10, 1, 10, 0));
        assertThat(response.methodology()).contains("HUD FMR 2BR");
    }

    @Test
    void returnsNoDataWhenZipHasNoHudRows() {
        when(repository.findLatestByZipCode("23220")).thenReturn(List.of());

        RentalEstimateResponse response = service.estimate(input(2));

        assertThat(response.status()).isEqualTo(RentalEstimateStatus.NO_DATA);
        assertThat(response.reason()).isEqualTo("hud_data_missing");
        assertThat(response.estimatedMonthlyRent()).isNull();
    }

    @Test
    void returnsNoDataWhenBaseRateIsMissing() {
        when(repository.findLatestByZipCode("23220")).thenReturn(List.of(
                new HudMarketData("23220", 1, new BigDecimal("1050.00"), 2026, hudSource,
                        LocalDateTime.now())));

        RentalEstimateResponse response = service.estimate(input(2));

        assertThat(response.status()).isEqualTo(RentalEstimateStatus.NO_DATA);
        assertThat(response.reason()).isEqualTo("hud_base_rate_missing");
        assertThat(response.estimatedMonthlyRent()).isNull();
    }

    @Test
    void usesBaseRateWhenOnlyTwoBedroomHudRowExists() {
        when(repository.findLatestByZipCode("23220")).thenReturn(List.of(
                new HudMarketData("23220", 2, new BigDecimal("1250.00"), 2026, hudSource,
                        LocalDateTime.of(2026, 10, 1, 10, 0))));

        RentalEstimateResponse response = service.estimate(
                new RentalInput(null, "23220", "US", "USD", new BigDecimal("95"), 3));

        assertThat(response.status()).isEqualTo(RentalEstimateStatus.AVAILABLE);
        assertThat(response.roomsCoefficient()).isEqualByComparingTo("1.000000");
        assertThat(response.referenceArea()).isEqualTo(95);
        assertThat(response.estimatedMonthlyRent()).isEqualByComparingTo("1250.00");
    }

    @Test
    void returnsNoDataForNonUsCountryWithoutQueryingHud() {
        RentalEstimateResponse response = service.estimate(
                new RentalInput(null, "23220", "GB", "USD", new BigDecimal("75"), 2));

        assertThat(response.status()).isEqualTo(RentalEstimateStatus.NO_DATA);
        assertThat(response.reason()).isEqualTo("unsupported_country");
        verifyNoInteractions(repository);
    }

    @Test
    void returnsNoDataForNonUsdCurrencyWithoutQueryingHud() {
        RentalEstimateResponse response = service.estimate(
                new RentalInput(null, "23220", "US", "EUR", new BigDecimal("75"), 2));

        assertThat(response.status()).isEqualTo(RentalEstimateStatus.NO_DATA);
        assertThat(response.reason()).isEqualTo("unsupported_currency");
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsInvalidCharacteristics() {
        assertThatThrownBy(() -> service.estimate(
                new RentalInput(null, " ", "US", "USD", new BigDecimal("75"), 2)))
                .isInstanceOf(InvalidRentalInputException.class);

        assertThatThrownBy(() -> service.estimate(
                new RentalInput(null, "23220", "US", "USD", BigDecimal.ZERO, 2)))
                .isInstanceOf(InvalidRentalInputException.class);

        assertThatThrownBy(() -> service.estimate(
                new RentalInput(null, "23220", "US", "USD", new BigDecimal("75"), 5)))
                .isInstanceOf(InvalidRentalInputException.class);

        verify(repository, never()).findLatestByZipCode("23220");
    }
}
