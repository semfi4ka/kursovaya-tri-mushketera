package com.example.kursach.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record RegisterRequestDto(
        @NotBlank(message = "Укажите фамилию и имя")
        String surname,

        @NotBlank(message = "Укажите фамилию и имя")
        String firstName,

        String patronymic,

        @NotNull(message = "Укажите корректную дату рождения")
        @PastOrPresent(message = "Укажите корректную дату рождения")
        LocalDate birthDate,

        @NotBlank(message = RegisterRequestDto.USERNAME_ERROR)
        @Pattern(regexp = "[A-Za-z0-9_.-]{3,64}", message = RegisterRequestDto.USERNAME_ERROR)
        String username,

        @NotBlank(message = "Укажите корректный номер телефона")
        @Size(max = 32, message = "Укажите корректный номер телефона")
        String phone,

        @NotBlank(message = "Укажите корректный email")
        @Pattern(regexp = "[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", message = "Укажите корректный email")
        @Size(max = 254, message = "Укажите корректный email")
        String email,

        @NotNull(message = "Пароль должен содержать не менее 8 символов")
        @Size(min = 8, message = "Пароль должен содержать не менее 8 символов")
        String password
) {
    private static final String USERNAME_ERROR =
            "Логин должен содержать 3–64 символа: латинские буквы, цифры, точку, дефис или подчёркивание";

    public RegisterRequestDto {
        username = trim(username);
        phone = trim(phone);
        email = trim(email);
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        return value.trim();
    }
}
