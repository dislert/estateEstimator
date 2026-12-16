package com.example.estateestimator.chat.service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.estateestimator.chat.dto.ChatResponse;
import com.example.estateestimator.chat.dto.ChatSummaryResponse;
import com.example.estateestimator.chat.dto.MessageDto;
import com.example.estateestimator.chat.dto.MessagePageResponse;
import com.example.estateestimator.chat.dto.ReadReceiptResponse;
import com.example.estateestimator.chat.dto.SendMessageRequest;
import com.example.estateestimator.chat.entity.Chat;
import com.example.estateestimator.chat.entity.Message;
import com.example.estateestimator.chat.exception.ChatAccessDeniedException;
import com.example.estateestimator.chat.exception.ChatNotFoundException;
import com.example.estateestimator.chat.exception.InvalidChatRequestException;
import com.example.estateestimator.chat.repository.ChatRepository;
import com.example.estateestimator.chat.repository.MessageRepository;
import com.example.estateestimator.property.entity.Property;
import com.example.estateestimator.property.entity.PropertyPhoto;
import com.example.estateestimator.property.repository.PropertyPhotoRepository;
import com.example.estateestimator.property.repository.PropertyRepository;

@Service
public class ChatService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ChatRepository chats;
    private final MessageRepository messages;
    private final PropertyRepository properties;
    private final PropertyPhotoRepository photos;
    private final ChatRealtimePublisher realtimePublisher;

    public ChatService(ChatRepository chats, MessageRepository messages,
                       PropertyRepository properties, PropertyPhotoRepository photos,
                       ChatRealtimePublisher realtimePublisher) {
        this.chats = chats;
        this.messages = messages;
        this.properties = properties;
        this.photos = photos;
        this.realtimePublisher = realtimePublisher;
    }

    @Transactional(readOnly = true)
    public java.util.List<ChatSummaryResponse> list(UUID userId) {
        return chats.findAllForUser(userId).stream()
                .map(chat -> toSummary(chat, userId))
                .sorted(Comparator
                        .comparing((ChatSummaryResponse item) -> item.lastMessage() != null
                                ? item.lastMessage().createdAt()
                                : item.createdAt())
                        .reversed())
                .toList();
    }

    @Transactional(readOnly = true)
    public ChatResponse get(UUID chatId, UUID userId) {
        Chat chat = requireParticipant(chatId, userId);
        PropertyInfo property = propertyInfo(chat.getPropertyId());
        return new ChatResponse(
                chat.getId(),
                chat.getPropertyId(),
                property.title(),
                property.photoUrl(),
                chat.getBuyerId(),
                chat.getOwnerId(),
                chat.getCreatedAt(),
                messages.countUnread(chatId, userId));
    }

    @Transactional(readOnly = true)
    public MessagePageResponse history(UUID chatId, UUID userId, int page, int size) {
        requireParticipant(chatId, userId);
        validatePage(page, size);
        Page<Message> result = messages.findByChatIdOrderByCreatedAtAscIdAsc(
                chatId, PageRequest.of(page, size));
        return MessagePageResponse.from(result);
    }

    @Transactional
    public MessageDto send(UUID chatId, UUID userId, SendMessageRequest request) {
        Chat chat = requireParticipant(chatId, userId);
        if (request == null) {
            throw new InvalidChatRequestException("Message payload is required");
        }
        String text = request.text() == null ? "" : request.text().trim();
        if (text.isEmpty()) {
            throw new InvalidChatRequestException("Message text is required");
        }
        if (text.length() > 5000) {
            throw new InvalidChatRequestException("Message text must not exceed 5000 characters");
        }
        Message message = messages.saveAndFlush(new Message(chatId, userId, text));
        MessageDto dto = MessageDto.from(message);
        realtimePublisher.publishMessage(chat, dto);
        return dto;
    }

    @Transactional
    public ReadReceiptResponse markRead(UUID chatId, UUID userId) {
        requireParticipant(chatId, userId);
        LocalDateTime readAt = LocalDateTime.now();
        int updated = messages.markIncomingAsRead(chatId, userId, readAt);
        return new ReadReceiptResponse(chatId, updated, readAt);
    }

    public Chat requireParticipant(UUID chatId, UUID userId) {
        Chat chat = chats.findById(chatId).orElseThrow(ChatNotFoundException::new);
        if (!chat.hasParticipant(userId)) {
            throw new ChatAccessDeniedException();
        }
        return chat;
    }

    private ChatSummaryResponse toSummary(Chat chat, UUID userId) {
        MessageDto lastMessage = messages.findFirstByChatIdOrderByCreatedAtDescIdDesc(chat.getId())
                .map(MessageDto::from)
                .orElse(null);
        long unread = messages.countUnread(chat.getId(), userId);
        PropertyInfo property = propertyInfo(chat.getPropertyId());
        return new ChatSummaryResponse(
                chat.getId(),
                chat.getPropertyId(),
                property.title(),
                property.photoUrl(),
                chat.getBuyerId(),
                chat.getOwnerId(),
                chat.getCreatedAt(),
                lastMessage,
                unread);
    }

    private PropertyInfo propertyInfo(UUID propertyId) {
        Property property = properties.findById(propertyId).orElse(null);
        if (property == null) {
            return new PropertyInfo(null, null);
        }
        String photoUrl = photos.findByPropertyIdOrderBySortOrderAscCreatedAtAsc(propertyId).stream()
                .findFirst()
                .map(PropertyPhoto::getFileUrl)
                .orElse(null);
        return new PropertyInfo(property.getTitle(), photoUrl);
    }

    private record PropertyInfo(String title, String photoUrl) {}

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new InvalidChatRequestException("page must be >= 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidChatRequestException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
