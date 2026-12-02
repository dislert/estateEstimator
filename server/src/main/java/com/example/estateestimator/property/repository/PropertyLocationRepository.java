package com.example.estateestimator.property.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.estateestimator.property.entity.PropertyLocation;

public interface PropertyLocationRepository extends JpaRepository<PropertyLocation, UUID> {
}
