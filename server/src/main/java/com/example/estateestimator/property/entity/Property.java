package com.example.estateestimator.property.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** Объявление о недвижимости. */
@Entity
@Table(name = "properties")
public class Property {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal price;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "property_type", nullable = false, length = 20)
    private String propertyType;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal area;

    @Column(nullable = false)
    private Integer rooms;

    @Column(nullable = false)
    private Integer bedrooms;

    @Convert(converter = PropertyStatusConverter.class)
    @Column(nullable = false, length = 20)
    private PropertyStatus status;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Property() {
        // для JPA
    }

    public Property(UUID ownerId, String title, String description, BigDecimal price, String currency,
                    String propertyType, BigDecimal area, Integer rooms, Integer bedrooms) {
        this.ownerId = ownerId;
        this.title = title;
        this.description = description;
        this.price = price;
        this.currency = currency;
        this.propertyType = propertyType;
        this.area = area;
        this.rooms = rooms;
        this.bedrooms = bedrooms;
        this.status = PropertyStatus.DRAFT;
    }

    public void update(String title, String description, BigDecimal price, String currency,
                       String propertyType, BigDecimal area, Integer rooms, Integer bedrooms) {
        this.title = title;
        this.description = description;
        this.price = price;
        this.currency = currency;
        this.propertyType = propertyType;
        this.area = area;
        this.rooms = rooms;
        this.bedrooms = bedrooms;
    }

    public void changeStatus(PropertyStatus status) {
        this.status = status;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public String getCurrency() {
        return currency;
    }

    public String getPropertyType() {
        return propertyType;
    }

    public BigDecimal getArea() {
        return area;
    }

    public Integer getRooms() {
        return rooms;
    }

    public Integer getBedrooms() {
        return bedrooms;
    }

    public PropertyStatus getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
