package com.example.estateestimator.chat.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;

/** Диалог покупателя и владельца по объекту. */
@Entity
@Table(name = "chats")
public class Chat {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "property_id", nullable = false)
    private UUID propertyId;

    @Column(name = "buyer_id", nullable = false)
    private UUID buyerId;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Chat() {
        // для JPA
    }

    public Chat(UUID propertyId, UUID buyerId, UUID ownerId) {
        this.propertyId = propertyId;
        this.buyerId = buyerId;
        this.ownerId = ownerId;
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

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public boolean hasParticipant(UUID userId) {
        return buyerId.equals(userId) || ownerId.equals(userId);
    }
}
