package com.example.estateestimator.chat.websocket;

import java.security.Principal;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import com.example.estateestimator.chat.entity.Chat;
import com.example.estateestimator.chat.repository.ChatRepository;
import com.example.estateestimator.security.AuthUser;
import com.example.estateestimator.security.JwtService;
import com.example.estateestimator.security.TokenRevocationService;
import com.example.estateestimator.user.repository.UserRepository;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;

/**
 * Аутентифицирует STOMP CONNECT по JWT из заголовка Authorization: Bearer <token>
 * и проверяет права на подписку/отправку в рамках диалога.
 */
@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Pattern CHAT_TOPIC = Pattern.compile("^/topic/chats/([0-9a-fA-F-]{36})$");
    private static final Pattern CHAT_SEND =
            Pattern.compile("^/app/chats/([0-9a-fA-F-]{36})/send$");
    private static final String CHAT_NOTIFICATION_QUEUE = "/user/queue/chat-notifications";

    private final JwtService jwtService;
    private final TokenRevocationService tokenRevocationService;
    private final UserRepository userRepository;
    private final ChatRepository chatRepository;

    public StompAuthChannelInterceptor(JwtService jwtService,
                                       TokenRevocationService tokenRevocationService,
                                       UserRepository userRepository,
                                       ChatRepository chatRepository) {
        this.jwtService = jwtService;
        this.tokenRevocationService = tokenRevocationService;
        this.userRepository = userRepository;
        this.chatRepository = chatRepository;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            accessor.setUser(authenticate(accessor));
            return message;
        }
        if (StompCommand.SEND.equals(command) || StompCommand.SUBSCRIBE.equals(command)) {
            Principal principal = accessor.getUser();
            if (!(principal instanceof AuthUser user)) {
                throw new MessagingException("Authentication required");
            }
            if (StompCommand.SEND.equals(command)) {
                authorizeSend(accessor, user);
            } else {
                authorizeSubscribe(accessor, user);
            }
        }
        return message;
    }

    private AuthUser authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null) {
            header = accessor.getFirstNativeHeader("authorization");
        }
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            throw new MessagingException("Missing Authorization: Bearer <token> header in STOMP CONNECT");
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        try {
            Jws<Claims> parsed = jwtService.parse(token);
            Claims claims = parsed.getPayload();
            UUID userId = UUID.fromString(claims.getSubject());
            if (tokenRevocationService.isRevoked(claims.getId())
                    || !userRepository.existsByIdAndBlockedFalse(userId)) {
                throw new MessagingException("Token is revoked or account is blocked");
            }
            List<String> roles = claims.get("roles", List.class);
            return new AuthUser(userId, claims.get("email", String.class),
                    roles == null ? List.of() : List.copyOf(roles));
        } catch (JwtException | IllegalArgumentException e) {
            throw new MessagingException("Invalid or expired JWT token", e);
        }
    }

    private void authorizeSend(StompHeaderAccessor accessor, AuthUser user) {
        String destination = accessor.getDestination();
        Matcher matcher = destination == null ? null : CHAT_SEND.matcher(destination);
        if (matcher == null || !matcher.matches()) {
            throw new MessagingException("SEND is allowed only to /app/chats/{chatId}/send");
        }
        if (!userRepository.existsByIdAndBlockedFalse(user.id())) {
            throw new MessagingException("Account is blocked or not found");
        }
        UUID chatId;
        try {
            chatId = UUID.fromString(matcher.group(1));
        } catch (IllegalArgumentException e) {
            throw new MessagingException("Invalid chat id in destination", e);
        }
        requireParticipant(chatId, user.id());
    }

    private void authorizeSubscribe(StompHeaderAccessor accessor, AuthUser user) {
        String destination = accessor.getDestination();
        if (destination == null) {
            throw new MessagingException("SUBSCRIBE destination is required");
        }
        if (CHAT_NOTIFICATION_QUEUE.equals(destination)) {
            return;
        }
        Matcher matcher = CHAT_TOPIC.matcher(destination);
        if (!matcher.matches()) {
            throw new MessagingException("Subscription destination is not allowed");
        }
        UUID chatId;
        try {
            chatId = UUID.fromString(matcher.group(1));
        } catch (IllegalArgumentException e) {
            throw new MessagingException("Invalid chat id in destination", e);
        }
        requireParticipant(chatId, user.id());
    }

    private void requireParticipant(UUID chatId, UUID userId) {
        Chat chat = chatRepository.findById(chatId)
                .orElseThrow(() -> new MessagingException("Chat not found"));
        if (!chat.hasParticipant(userId)) {
            throw new MessagingException("Access to chat denied");
        }
    }
}
