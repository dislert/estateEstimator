package com.example.estateestimator.application.entity;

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

/** Заявка покупателя на объект. */
@Entity
@Table(name = "applications")
public class PropertyApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "property_id", nullable = false)
    private UUID propertyId;

    @Column(name = "buyer_id", nullable = false)
    private UUID buyerId;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "chat_id", nullable = false)
    private UUID chatId;

    @Column(nullable = false, columnDefinition = "text")
    private String message;

    @Convert(converter = ApplicationStatusConverter.class)
    @Column(nullable = false, length = 20)
    private ApplicationStatus status;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected PropertyApplication() {
        // для JPA
    }

    public PropertyApplication(UUID propertyId, UUID buyerId, UUID ownerId, UUID chatId, String message) {
        this.propertyId = propertyId;
        this.buyerId = buyerId;
        this.ownerId = ownerId;
        this.chatId = chatId;
        this.message = message;
        this.status = ApplicationStatus.NEW;
    }

    public void changeStatus(ApplicationStatus status) {
        this.status = status;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPropertyId() {
        return propertyId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public UUID getChatId() {
        return chatId;
    }

    public String getMessage() {
        return message;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
