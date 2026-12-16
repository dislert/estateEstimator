package com.example.estateestimator.chat.dto;

import java.util.List;

import org.springframework.data.domain.Page;

import com.example.estateestimator.chat.entity.Message;

public record MessagePageResponse(
        List<MessageDto> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
    public static MessagePageResponse from(Page<Message> page) {
        return new MessagePageResponse(
                page.getContent().stream().map(MessageDto::from).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast());
    }
}
