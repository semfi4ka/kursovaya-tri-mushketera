package com.example.kursach.api.dto;

import java.time.LocalDate;

public record UserProfileResponseDto(
        long id,
        String surname,
        String firstName,
        String patronymic,
        LocalDate birthDate,
        String username,
        String phone,
        String email,
        String about,
        String clientNotes,
        boolean hasPhoto
) {
}
