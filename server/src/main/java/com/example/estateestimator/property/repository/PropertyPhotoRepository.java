package com.example.estateestimator.property.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.estateestimator.property.entity.PropertyPhoto;

public interface PropertyPhotoRepository extends JpaRepository<PropertyPhoto, UUID> {

    List<PropertyPhoto> findByPropertyIdOrderBySortOrderAscCreatedAtAsc(UUID propertyId);

    Optional<PropertyPhoto> findByIdAndPropertyId(UUID id, UUID propertyId);

    Optional<PropertyPhoto> findTopByPropertyIdOrderBySortOrderDesc(UUID propertyId);
}
