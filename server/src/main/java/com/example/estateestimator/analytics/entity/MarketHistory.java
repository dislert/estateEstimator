package com.example.estateestimator.analytics.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.example.estateestimator.rental.entity.DataSource;

/** Историческая рыночная метрика по территории (FHFA HPI, Zillow ZHVI/ZORI и т.п.). */
@Entity
@Table(name = "market_history")
public class MarketHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "territory_level", nullable = false, length = 20)
    private String territoryLevel;

    @Column(name = "zip_code", nullable = false, length = 20)
    private String zipCode;

    @Column(name = "region_code", nullable = false, length = 20)
    private String regionCode;

    @Column(name = "metric_name", nullable = false, length = 100)
    private String metricName;

    @Column(name = "period_date", nullable = false)
    private LocalDate periodDate;

    @Column(nullable = false, precision = 12, scale = 4)
    private BigDecimal value;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_id", nullable = false)
    private DataSource source;

    @Column(name = "loaded_at", nullable = false)
    private LocalDateTime loadedAt;

    protected MarketHistory() {
        // для JPA
    }

    public MarketHistory(String territoryLevel, String zipCode, String regionCode,
                         String metricName, LocalDate periodDate, BigDecimal value,
                         DataSource source, LocalDateTime loadedAt) {
        this.territoryLevel = territoryLevel;
        this.zipCode = zipCode;
        this.regionCode = regionCode;
        this.metricName = metricName;
        this.periodDate = periodDate;
        this.value = value;
        this.source = source;
        this.loadedAt = loadedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getTerritoryLevel() {
        return territoryLevel;
    }

    public String getZipCode() {
        return zipCode;
    }

    public String getRegionCode() {
        return regionCode;
    }

    public String getMetricName() {
        return metricName;
    }

    public LocalDate getPeriodDate() {
        return periodDate;
    }

    public BigDecimal getValue() {
        return value;
    }

    public DataSource getSource() {
        return source;
    }

    public LocalDateTime getLoadedAt() {
        return loadedAt;
    }
}
