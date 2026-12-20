package com.example.kursach.api.dto;

import com.example.kursach.api.entity.UserRole;

public record AuthResponseDto(
        long userId,
        String username,
        UserRole role
) {
}
