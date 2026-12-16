package com.example.estateestimator.application.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.estateestimator.application.entity.ApplicationStatus;
import com.example.estateestimator.application.entity.PropertyApplication;

public interface PropertyApplicationRepository extends JpaRepository<PropertyApplication, UUID> {

    @Query("""
            select a from PropertyApplication a
            where a.buyerId = :userId or a.ownerId = :userId
            order by a.updatedAt desc
            """)
    List<PropertyApplication> findAllForUser(@Param("userId") UUID userId);

    List<PropertyApplication> findByBuyerIdOrderByUpdatedAtDesc(UUID buyerId);

    List<PropertyApplication> findByOwnerIdOrderByUpdatedAtDesc(UUID ownerId);

    @Query("""
            select a from PropertyApplication a
            where a.propertyId = :propertyId
              and a.buyerId = :buyerId
              and a.status in :statuses
            order by a.createdAt desc
            """)
    Optional<PropertyApplication> findActive(@Param("propertyId") UUID propertyId,
                                              @Param("buyerId") UUID buyerId,
                                              @Param("statuses") Collection<ApplicationStatus> statuses);
}
