package com.example.kursach.api.dto;

public record ProfilePhotoDto(
        byte[] bytes,
        String contentType
) {
}
