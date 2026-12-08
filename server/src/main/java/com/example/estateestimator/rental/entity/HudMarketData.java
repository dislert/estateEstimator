package com.example.estateestimator.rental.entity;

import java.math.BigDecimal;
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

/** Базовая ставка HUD Fair Market Rent для ZIP-кода и количества спален. */
@Entity
@Table(name = "hud_market_data")
public class HudMarketData {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "zip_code", nullable = false, length = 20)
    private String zipCode;

    @Column(nullable = false)
    private int bedrooms;

    @Column(name = "median_rent", nullable = false, precision = 10, scale = 2)
    private BigDecimal medianRent;

    @Column(name = "fiscal_year", nullable = false)
    private int fiscalYear;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_id", nullable = false)
    private DataSource source;

    @Column(name = "loaded_at", nullable = false)
    private LocalDateTime loadedAt;

    protected HudMarketData() {
        // для JPA
    }

    public HudMarketData(String zipCode, int bedrooms, BigDecimal medianRent, int fiscalYear,
                         DataSource source, LocalDateTime loadedAt) {
        this.zipCode = zipCode;
        this.bedrooms = bedrooms;
        this.medianRent = medianRent;
        this.fiscalYear = fiscalYear;
        this.source = source;
        this.loadedAt = loadedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getZipCode() {
        return zipCode;
    }

    public int getBedrooms() {
        return bedrooms;
    }

    public BigDecimal getMedianRent() {
        return medianRent;
    }

    public int getFiscalYear() {
        return fiscalYear;
    }

    public DataSource getSource() {
        return source;
    }

    public LocalDateTime getLoadedAt() {
        return loadedAt;
    }
}
