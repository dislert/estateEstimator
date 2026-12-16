package com.example.estateestimator.analytics.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.estateestimator.analytics.dto.MarketHistoryPoint;
import com.example.estateestimator.analytics.dto.MarketHistoryResponse;
import com.example.estateestimator.analytics.entity.MarketHistory;
import com.example.estateestimator.analytics.exception.InvalidAnalyticsQueryException;
import com.example.estateestimator.analytics.repository.MarketHistoryRepository;
import com.example.estateestimator.rental.dto.RentalSource;

@Service
public class MarketHistoryService {

    private static final Set<String> TERRITORY_LEVELS = Set.of("state", "metro", "county", "zip");

    private final MarketHistoryRepository repository;

    public MarketHistoryService(MarketHistoryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public MarketHistoryResponse history(String territoryLevel, String zipCode, String regionCode,
                                         String metricName, LocalDate from, LocalDate to) {
        String level = clean(territoryLevel);
        if (level != null) {
            level = level.toLowerCase(Locale.ROOT);
            if (!TERRITORY_LEVELS.contains(level)) {
                throw new InvalidAnalyticsQueryException(
                        "territoryLevel must be one of state, metro, county, zip");
            }
        }
        String zip = clean(zipCode);
        String region = clean(regionCode);
        String metric = clean(metricName);

        if (level == null && zip == null && region == null && metric == null) {
            throw new InvalidAnalyticsQueryException(
                    "Specify at least one of territoryLevel, zipCode, regionCode or metricName");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidAnalyticsQueryException("from must be <= to");
        }

        List<MarketHistory> rows = repository.search(level, zip, region, metric, from, to);
        List<MarketHistoryPoint> points = rows.stream()
                .map(row -> new MarketHistoryPoint(
                        row.getMetricName(),
                        row.getTerritoryLevel(),
                        row.getZipCode(),
                        row.getRegionCode(),
                        row.getPeriodDate(),
                        row.getValue(),
                        RentalSource.from(row.getSource()),
                        row.getLoadedAt()))
                .toList();

        return new MarketHistoryResponse(level, zip, region, metric, from, to, points, LocalDateTime.now());
    }

    private static String clean(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
