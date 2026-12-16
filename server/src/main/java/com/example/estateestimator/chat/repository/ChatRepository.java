package com.example.estateestimator.chat.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.estateestimator.chat.entity.Chat;
import com.example.estateestimator.chat.entity.Message;

public interface ChatRepository extends JpaRepository<Chat, UUID> {

    Optional<Chat> findByPropertyIdAndBuyerIdAndOwnerId(UUID propertyId, UUID buyerId, UUID ownerId);

    @Query("""
            select c from Chat c
            where c.buyerId = :userId or c.ownerId = :userId
            order by c.createdAt desc
            """)
    List<Chat> findAllForUser(@Param("userId") UUID userId);
}
