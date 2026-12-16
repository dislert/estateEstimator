package com.example.estateestimator.chat.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.estateestimator.chat.dto.ChatResponse;
import com.example.estateestimator.chat.dto.ChatSummaryResponse;
import com.example.estateestimator.chat.dto.MessageDto;
import com.example.estateestimator.chat.dto.MessagePageResponse;
import com.example.estateestimator.chat.dto.ReadReceiptResponse;
import com.example.estateestimator.chat.dto.SendMessageRequest;
import com.example.estateestimator.chat.service.ChatService;
import com.example.estateestimator.security.AuthUser;

/** Диалоги и сообщения. Доступ только участникам диалога. */
@RestController
@RequestMapping("/api/v1/chats")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @GetMapping
    public List<ChatSummaryResponse> list(@AuthenticationPrincipal AuthUser principal) {
        return chatService.list(principal.id());
    }

    @GetMapping("/{chatId}")
    public ChatResponse get(@PathVariable UUID chatId,
                            @AuthenticationPrincipal AuthUser principal) {
        return chatService.get(chatId, principal.id());
    }

    @GetMapping("/{chatId}/messages")
    public MessagePageResponse messages(@PathVariable UUID chatId,
                                        @AuthenticationPrincipal AuthUser principal,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "50") int size) {
        return chatService.history(chatId, principal.id(), page, size);
    }

    @PostMapping("/{chatId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageDto send(@PathVariable UUID chatId,
                           @AuthenticationPrincipal AuthUser principal,
                           @Valid @RequestBody SendMessageRequest request) {
        return chatService.send(chatId, principal.id(), request);
    }

    @PostMapping("/{chatId}/read")
    public ReadReceiptResponse markRead(@PathVariable UUID chatId,
                                        @AuthenticationPrincipal AuthUser principal) {
        return chatService.markRead(chatId, principal.id());
    }
}
