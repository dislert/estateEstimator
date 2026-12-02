package com.example.estateestimator.property.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.estateestimator.property.entity.Property;

public interface PropertyRepository extends JpaRepository<Property, UUID> {

    List<Property> findByOwnerIdOrderByUpdatedAtDesc(UUID ownerId);
}
