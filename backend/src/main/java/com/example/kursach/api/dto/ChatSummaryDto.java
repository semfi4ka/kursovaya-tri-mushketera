package com.example.kursach.api.dto;

import java.time.LocalDateTime;

public record ChatSummaryDto(long id, String orderTitle, String participantName,
                             String lastMessage, LocalDateTime updatedAt, boolean unread) {
}
