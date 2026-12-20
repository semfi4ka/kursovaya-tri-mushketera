package com.example.kursach.api.dto;

import java.time.LocalDateTime;

public record ChatMessageDto(long id, long senderId, String senderName, String text,
                             LocalDateTime createdAt) {
}
