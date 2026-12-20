package com.example.kursach.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProfileUpdateRequestDto(
        @NotBlank(message = "Укажите фамилию и имя")
        String surname,

        @NotBlank(message = "Укажите фамилию и имя")
        String firstName,

        String patronymic,

        @Size(max = 2000, message = "Текст анкеты не должен превышать 2000 символов")
        String about,

        @Size(max = 2000, message = "Текст анкеты не должен превышать 2000 символов")
        String clientNotes
) {
}
