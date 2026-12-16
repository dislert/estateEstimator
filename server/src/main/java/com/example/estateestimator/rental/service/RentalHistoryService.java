package com.example.estateestimator.rental.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.estateestimator.rental.dto.RentalEstimateResponse;
import com.example.estateestimator.rental.dto.RentalEstimateStatus;
import com.example.estateestimator.rental.dto.RentalHistoryPoint;
import com.example.estateestimator.rental.dto.RentalHistoryResponse;
import com.example.estateestimator.rental.dto.RentalInput;
import com.example.estateestimator.rental.dto.RentalSource;
import com.example.estateestimator.rental.entity.HudMarketData;
import com.example.estateestimator.rental.exception.InvalidRentalInputException;
import com.example.estateestimator.rental.repository.HudMarketDataRepository;

/** История HUD-оценки аренды: по одной точке на каждый доступный фискальный год. */
@Service
public class RentalHistoryService {

    private final HudMarketDataRepository hudRates;
    private final RentalCalculator calculator;

    public RentalHistoryService(HudMarketDataRepository hudRates, RentalCalculator calculator) {
        this.hudRates = hudRates;
        this.calculator = calculator;
    }

    @Transactional(readOnly = true)
    public RentalHistoryResponse history(RentalInput input, Integer fromYear, Integer toYear) {
        RentalInput normalized = RentalEstimateService.normalize(input);
        if (fromYear != null && toYear != null && fromYear > toYear) {
            throw new InvalidRentalInputException("fromYear must be <= toYear");
        }
        if (!"US".equals(normalized.countryCode()) || !"USD".equals(normalized.currency())) {
            throw new InvalidRentalInputException("HUD rental history is available only for US properties in USD");
        }

        List<HudMarketData> rows = hudRates.findAllByZipCode(normalized.zipCode());
        if (rows.isEmpty()) {
            return new RentalHistoryResponse(
                    normalized.propertyId(), normalized.zipCode(), normalized.countryCode(),
                    normalized.currency(), normalized.area(), normalized.bedrooms(),
                    fromYear, toYear, "hud_data_missing",
                    "HUD Fair Market Rent history is not available for this ZIP code.",
                    List.of(), RentalEstimateResponse.METHODOLOGY, LocalDateTime.now());
        }

        Map<Integer, List<HudMarketData>> byYear = new TreeMap<>();
        for (HudMarketData row : rows) {
            if (fromYear != null && row.getFiscalYear() < fromYear) {
                continue;
            }
            if (toYear != null && row.getFiscalYear() > toYear) {
                continue;
            }
            byYear.computeIfAbsent(row.getFiscalYear(), key -> new ArrayList<>()).add(row);
        }

        List<RentalHistoryPoint> points = new ArrayList<>();
        for (Map.Entry<Integer, List<HudMarketData>> entry : byYear.entrySet()) {
            points.add(toPoint(entry.getKey(), entry.getValue(), normalized));
        }

        String reason = points.isEmpty() ? "no_data_in_period" : null;
        String message = points.isEmpty() ? "HUD history is not available for the requested period." : null;
        return new RentalHistoryResponse(
                normalized.propertyId(), normalized.zipCode(), normalized.countryCode(),
                normalized.currency(), normalized.area(), normalized.bedrooms(),
                fromYear, toYear, reason, message, points,
                RentalEstimateResponse.METHODOLOGY, LocalDateTime.now());
    }

    private RentalHistoryPoint toPoint(int fiscalYear, List<HudMarketData> yearRows, RentalInput input) {
        HudMarketData baseRate = yearRows.stream()
                .filter(rate -> rate.getBedrooms() == RentalCalculator.HUD_BASE_BEDROOMS)
                .findFirst()
                .orElse(null);
        HudMarketData bedroomRate = yearRows.stream()
                .filter(rate -> rate.getBedrooms() == input.bedrooms())
                .findFirst()
                .orElse(null);
        HudMarketData sourceRow = baseRate != null ? baseRate : bedroomRate != null ? bedroomRate : yearRows.getFirst();
        RentalSource source = sourceRow.getSource() == null ? null : RentalSource.from(sourceRow.getSource());

        if (baseRate == null || !RentalEstimateService.positive(baseRate)) {
            return new RentalHistoryPoint(fiscalYear, RentalEstimateStatus.NO_DATA,
                    "hud_base_rate_missing", null, null, null, null, null, null,
                    source, sourceRow.getLoadedAt(), RentalEstimateResponse.METHODOLOGY);
        }
        if (bedroomRate == null || !RentalEstimateService.positive(bedroomRate)) {
            return new RentalHistoryPoint(fiscalYear, RentalEstimateStatus.NO_DATA,
                    "hud_bedroom_rate_missing", null, baseRate.getMedianRent(), null, null, null, null,
                    source, sourceRow.getLoadedAt(), RentalEstimateResponse.METHODOLOGY);
        }

        RentalCalculator.Calculation calculation = calculator.calculate(
                baseRate.getMedianRent(), bedroomRate.getMedianRent(),
                input.area(), input.bedrooms());
        return new RentalHistoryPoint(
                fiscalYear,
                RentalEstimateStatus.AVAILABLE,
                null,
                calculation.estimatedMonthlyRent(),
                calculation.hudBaseRate(),
                calculation.hudBedroomRate(),
                calculation.areaCoefficient(),
                calculation.roomsCoefficient(),
                calculation.referenceArea(),
                source,
                sourceRow.getLoadedAt(),
                RentalEstimateResponse.METHODOLOGY);
    }
}
