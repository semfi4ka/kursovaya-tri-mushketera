package com.example.kursach.api.dto;

public record OrderImageDto(
        byte[] bytes,
        String contentType
) {
}
