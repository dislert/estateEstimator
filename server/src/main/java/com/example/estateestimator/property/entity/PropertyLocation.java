package com.example.estateestimator.property.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Геолокация объявления. Первичный ключ совпадает с properties.id. */
@Entity
@Table(name = "locations")
public class PropertyLocation {

    @Id
    @Column(name = "property_id")
    private UUID propertyId;

    @Column(name = "zip_code", nullable = false, length = 20)
    private String zipCode;

    @Column(nullable = false, length = 2)
    private String country;

    @Column(length = 100)
    private String region;

    @Column(nullable = false, length = 100)
    private String city;

    @Column(length = 255)
    private String street;

    @Column(name = "house_number", length = 20)
    private String houseNumber;

    @Column(nullable = false, precision = 10, scale = 8)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 11, scale = 8)
    private BigDecimal longitude;

    @Column(name = "is_manually_entered", nullable = false)
    private boolean manuallyEntered;

    @Column(name = "geocoded_at")
    private LocalDateTime geocodedAt;

    protected PropertyLocation() {
        // для JPA
    }

    public PropertyLocation(UUID propertyId, String zipCode, String country, String region, String city,
                            String street, String houseNumber, BigDecimal latitude, BigDecimal longitude,
                            boolean manuallyEntered) {
        this.propertyId = propertyId;
        this.zipCode = zipCode;
        this.country = country;
        this.region = region;
        this.city = city;
        this.street = street;
        this.houseNumber = houseNumber;
        this.latitude = latitude;
        this.longitude = longitude;
        this.manuallyEntered = manuallyEntered;
    }

    public void update(String zipCode, String country, String region, String city, String street,
                       String houseNumber, BigDecimal latitude, BigDecimal longitude, boolean manuallyEntered) {
        this.zipCode = zipCode;
        this.country = country;
        this.region = region;
        this.city = city;
        this.street = street;
        this.houseNumber = houseNumber;
        this.latitude = latitude;
        this.longitude = longitude;
        this.manuallyEntered = manuallyEntered;
    }

    public UUID getPropertyId() {
        return propertyId;
    }

    public String getZipCode() {
        return zipCode;
    }

    public String getCountry() {
        return country;
    }

    public String getRegion() {
        return region;
    }

    public String getCity() {
        return city;
    }

    public String getStreet() {
        return street;
    }

    public String getHouseNumber() {
        return houseNumber;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public boolean isManuallyEntered() {
        return manuallyEntered;
    }

    public LocalDateTime getGeocodedAt() {
        return geocodedAt;
    }
}
