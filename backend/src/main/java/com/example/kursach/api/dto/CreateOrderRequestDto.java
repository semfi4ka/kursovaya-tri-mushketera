package com.example.kursach.api.dto;

import com.example.kursach.api.entity.WorkMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateOrderRequestDto(
        @NotNull(message = "Не указан идентификатор публикации")
        UUID submissionId,

        @NotBlank(message = "Укажите название вакансии")
        @Size(max = 200, message = "Название должно содержать до 200 символов")
        String title,

        @NotBlank(message = "Заполните описание вакансии")
        @Size(max = 5000, message = "Описание должно содержать до 5000 символов")
        String description,

        @Size(max = 100, message = "Название города должно содержать до 100 символов")
        String city,

        @NotNull(message = "Выберите формат работы")
        WorkMode workMode,

        @PositiveOrZero(message = "Выплата не может быть отрицательной")
        Integer payout
) {
}
