package com.example.estateestimator.chat.websocket;

import java.security.Principal;

import org.springframework.messaging.MessagingException;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

import com.example.estateestimator.chat.dto.SendMessageRequest;
import com.example.estateestimator.chat.service.ChatService;
import com.example.estateestimator.security.AuthUser;

/**
 * STOMP endpoint: /app/chats/{chatId}/send с JSON {"text":"..."}.
 * Сообщение сохраняется в БД и рассылается подписчикам /topic/chats/{chatId}.
 */
@Controller
public class ChatWebSocketController {

    private final ChatService chatService;

    public ChatWebSocketController(ChatService chatService) {
        this.chatService = chatService;
    }

    @MessageMapping("/chats/{chatId}/send")
    public void send(@DestinationVariable java.util.UUID chatId,
                     @Payload SendMessageRequest request,
                     Principal principal) {
        if (!(principal instanceof AuthUser user)) {
            throw new MessagingException("Authentication required");
        }
        chatService.send(chatId, user.id(), request);
    }
}
