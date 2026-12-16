package com.example.estateestimator.chat.service;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import com.example.estateestimator.chat.dto.MessageDto;
import com.example.estateestimator.chat.entity.Chat;

/** Публикация новых сообщений в STOMP: комната диалога и персональные уведомления участников. */
@Service
public class ChatRealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public ChatRealtimePublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void publishMessage(Chat chat, MessageDto message) {
        messagingTemplate.convertAndSend("/topic/chats/" + chat.getId(), message);
        messagingTemplate.convertAndSendToUser(
                chat.getBuyerId().toString(), "/queue/chat-notifications", message);
        messagingTemplate.convertAndSendToUser(
                chat.getOwnerId().toString(), "/queue/chat-notifications", message);
    }
}
