package com.example.kursach.api.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequestDto(
        @NotBlank(message = "Введите логин/email и пароль")
        String identifier,

        @NotBlank(message = "Введите логин/email и пароль")
        String password
) {
}
