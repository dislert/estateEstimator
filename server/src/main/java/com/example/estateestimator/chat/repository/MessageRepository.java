package com.example.estateestimator.chat.repository;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.estateestimator.chat.entity.Message;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    Page<Message> findByChatIdOrderByCreatedAtAscIdAsc(UUID chatId, Pageable pageable);

    Optional<Message> findFirstByChatIdOrderByCreatedAtDescIdDesc(UUID chatId);

    @Query("""
            select count(m) from Message m
            where m.chatId = :chatId and m.senderId <> :userId and m.read = false
            """)
    long countUnread(@Param("chatId") UUID chatId, @Param("userId") UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Message m
            set m.read = true, m.readAt = :readAt
            where m.chatId = :chatId and m.senderId <> :userId and m.read = false
            """)
    int markIncomingAsRead(@Param("chatId") UUID chatId,
                           @Param("userId") UUID userId,
                           @Param("readAt") LocalDateTime readAt);
}
