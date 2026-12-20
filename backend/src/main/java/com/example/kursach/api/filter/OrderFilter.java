package com.example.kursach.api.filter;

import com.example.kursach.api.entity.WorkMode;

public record OrderFilter(String query, String city, Integer minPrice, Integer maxPrice, WorkMode workMode) {
    public OrderFilter {
        query = query.strip();
        city = city.strip();
    }

    public boolean hasValidPriceRange() {
        return (minPrice == null || minPrice >= 0)
                && (maxPrice == null || maxPrice >= 0)
                && (minPrice == null || maxPrice == null || minPrice <= maxPrice);
    }
}
