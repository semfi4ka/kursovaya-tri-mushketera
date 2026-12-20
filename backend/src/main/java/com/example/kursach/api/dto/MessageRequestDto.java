package com.example.kursach.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MessageRequestDto(
        @NotBlank(message = "Напишите сообщение")
        @Size(max = 2000, message = "Сообщение должно содержать до 2000 символов")
        String text
) {
}
