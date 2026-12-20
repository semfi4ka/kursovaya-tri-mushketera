package com.example.kursach.api;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class OrderRepository {
    private static final String SELECT_ORDERS = """
            SELECT id, published_on, is_new, title, description, city, work_mode, payout,
                   latitude, longitude, image IS NOT NULL AS has_image
            FROM orders
            """;

    private static final RowMapper<Order> ORDER_ROW = (row, index) -> new Order(
            row.getLong("id"), row.getObject("published_on", LocalDate.class),
            row.getBoolean("is_new"), row.getString("title"), row.getString("description"),
            row.getString("city"), WorkMode.valueOf(row.getString("work_mode")),
            row.getObject("payout", Integer.class), row.getObject("latitude", Double.class),
            row.getObject("longitude", Double.class), row.getBoolean("has_image"));

    private final JdbcTemplate jdbc;

    public OrderRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<Order> findAll(String query, String city, Integer minPrice, Integer maxPrice, WorkMode workMode) {
        List<String> conditions = new ArrayList<>();
        List<Object> parameters = new ArrayList<>();
        if (!query.isBlank()) {
            conditions.add("""
                    LOCATE(?, CONCAT_WS(' ', title, description, city, payout, search_keywords,
                        CASE work_mode WHEN 'REMOTE' THEN 'Дистанционно' ELSE 'На месте' END)) > 0
                    """);
            parameters.add(query);
        }
        if (!city.isBlank()) {
            conditions.add("city = ?");
            parameters.add(city);
        }
        if (minPrice != null) {
            conditions.add("payout >= ?");
            parameters.add(minPrice);
        }
        if (maxPrice != null) {
            conditions.add("payout <= ?");
            parameters.add(maxPrice);
        }
        if (workMode != null) {
            conditions.add("work_mode = ?");
            parameters.add(workMode.name());
        }
        String where = conditions.isEmpty() ? "" : "WHERE " + String.join(" AND ", conditions);
        return jdbc.query(SELECT_ORDERS + where + " ORDER BY published_on DESC, id DESC",
                ORDER_ROW, parameters.toArray());
    }

    Optional<Order> findById(long id) {
        return jdbc.query(SELECT_ORDERS + "WHERE id = ?", ORDER_ROW, id).stream().findFirst();
    }

    List<String> findCities() {
        return jdbc.queryForList("SELECT DISTINCT city FROM orders WHERE city IS NOT NULL AND city <> '' ORDER BY city",
                String.class);
    }

    Optional<byte[]> findImage(long id) {
        return jdbc.query("SELECT image FROM orders WHERE id = ? AND image IS NOT NULL",
                (row, index) -> row.getBytes("image"), id).stream().findFirst();
    }

    public enum WorkMode { REMOTE, ON_SITE }

    public record Order(long id, LocalDate publishedOn, boolean newOrder, String title,
                        String description, String city, WorkMode workMode, Integer payout,
                        Double latitude, Double longitude, boolean hasImage) { }
}
