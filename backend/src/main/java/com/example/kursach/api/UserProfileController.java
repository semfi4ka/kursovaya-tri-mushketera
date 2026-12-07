package com.example.kursach.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/{userId}/profile")
public class UserProfileController {
    private static final int MAX_PHOTO_BYTES = 5 * 1024 * 1024;

    private final JdbcTemplate jdbcTemplate;

    public UserProfileController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    public ResponseEntity<?> getProfile(@PathVariable long userId) {
        List<UserProfile> profiles = jdbcTemplate.query(
                "SELECT id, surname, first_name, patronymic, birth_date, username, phone, email, " +
                        "about, client_notes, profile_photo IS NOT NULL AS has_photo " +
                        "FROM users WHERE id = ?",
                (resultSet, rowNum) -> new UserProfile(
                        resultSet.getLong("id"),
                        resultSet.getString("surname"),
                        resultSet.getString("first_name"),
                        resultSet.getString("patronymic"),
                        resultSet.getDate("birth_date").toLocalDate(),
                        resultSet.getString("username"),
                        resultSet.getString("phone"),
                        resultSet.getString("email"),
                        resultSet.getString("about"),
                        resultSet.getString("client_notes"),
                        resultSet.getBoolean("has_photo")),
                userId);
        if (profiles.isEmpty()) return error(HttpStatus.NOT_FOUND, "Анкета не найдена");
        return ResponseEntity.ok(profiles.get(0));
    }

    @PutMapping
    public ResponseEntity<?> updateProfile(
            @PathVariable long userId,
            @RequestBody ProfileUpdateRequest request) {
        if (request == null || isBlank(request.surname()) || isBlank(request.firstName())) {
            return error(HttpStatus.BAD_REQUEST, "Укажите фамилию и имя");
        }
        if (length(request.about()) > 2000 || length(request.clientNotes()) > 2000) {
            return error(HttpStatus.BAD_REQUEST, "Текст анкеты не должен превышать 2000 символов");
        }
        if (!userExists(userId)) return error(HttpStatus.NOT_FOUND, "Анкета не найдена");

        jdbcTemplate.update(
                "UPDATE users SET surname = ?, first_name = ?, patronymic = ?, about = ?, client_notes = ? " +
                        "WHERE id = ?",
                request.surname().trim(),
                request.firstName().trim(),
                cleanOptional(request.patronymic()),
                cleanOptional(request.about()),
                cleanOptional(request.clientNotes()),
                userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/photo")
    public ResponseEntity<?> getPhoto(@PathVariable long userId) {
        List<ProfilePhoto> photos = jdbcTemplate.query(
                "SELECT profile_photo, profile_photo_content_type FROM users WHERE id = ?",
                (resultSet, rowNum) -> new ProfilePhoto(
                        resultSet.getBytes("profile_photo"),
                        resultSet.getString("profile_photo_content_type")),
                userId);
        if (photos.isEmpty()) return error(HttpStatus.NOT_FOUND, "Анкета не найдена");
        ProfilePhoto photo = photos.get(0);
        if (photo.bytes() == null || photo.bytes().length == 0) {
            return error(HttpStatus.NOT_FOUND, "Фото профиля не выбрано");
        }
        MediaType contentType = MediaType.parseMediaType(photo.contentType());
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(contentType)
                .body(photo.bytes());
    }

    @PutMapping("/photo")
    public ResponseEntity<?> savePhoto(
            @PathVariable long userId,
            @RequestHeader(value = HttpHeaders.CONTENT_TYPE, required = false) String contentType,
            @RequestBody(required = false) byte[] bytes) {
        if (!userExists(userId)) return error(HttpStatus.NOT_FOUND, "Анкета не найдена");
        if (bytes == null || bytes.length == 0) {
            return error(HttpStatus.BAD_REQUEST, "Выберите изображение");
        }
        if (bytes.length > MAX_PHOTO_BYTES) {
            return error(HttpStatus.PAYLOAD_TOO_LARGE, "Фото должно быть меньше 5 МБ");
        }

        String normalizedType = contentType == null ? "" : contentType.split(";", 2)[0]
                .trim().toLowerCase(Locale.ROOT);
        if (!MediaType.IMAGE_JPEG_VALUE.equals(normalizedType)
                && !MediaType.IMAGE_PNG_VALUE.equals(normalizedType)
                && !"image/webp".equals(normalizedType)) {
            return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Поддерживаются JPEG, PNG и WebP");
        }
        if (!hasMatchingImageSignature(bytes, normalizedType)) {
            return error(HttpStatus.BAD_REQUEST, "Файл не является изображением выбранного типа");
        }

        jdbcTemplate.update(
                "UPDATE users SET profile_photo = ?, profile_photo_content_type = ? WHERE id = ?",
                bytes, normalizedType, userId);
        return ResponseEntity.noContent().build();
    }

    private boolean userExists(long userId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE id = ?", Integer.class, userId);
        return count != null && count > 0;
    }

    private boolean hasMatchingImageSignature(byte[] bytes, String contentType) {
        if (MediaType.IMAGE_JPEG_VALUE.equals(contentType)) {
            return bytes.length >= 3 && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
        }
        if (MediaType.IMAGE_PNG_VALUE.equals(contentType)) {
            return bytes.length >= 8 && (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
        }
        return "image/webp".equals(contentType) && bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ApiError(message));
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private int length(String value) {
        return value == null ? 0 : value.length();
    }

    private String cleanOptional(String value) {
        return isBlank(value) ? null : value.trim();
    }

    public record UserProfile(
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
            boolean hasPhoto) { }

    public record ProfileUpdateRequest(
            String surname,
            String firstName,
            String patronymic,
            String about,
            String clientNotes) { }

    private record ProfilePhoto(byte[] bytes, String contentType) { }
    public record ApiError(String message) { }
}
