package com.example.kursach.api.dto;

import java.time.LocalDate;

public record OrderResponseDto(
        long id,
        LocalDate publishedOn,
        boolean newOrder,
        String title,
        String description,
        String city,
        String workMode,
        Integer payout,
        Double latitude,
        Double longitude,
        boolean hasImage,
        boolean hasEmployer
) {
}
