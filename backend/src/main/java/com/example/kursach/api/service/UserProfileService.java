package com.example.kursach.api.service;

import com.example.kursach.api.dto.ProfileUpdateRequestDto;
import com.example.kursach.api.dto.ProfilePhotoDto;
import com.example.kursach.api.dto.UserProfileResponseDto;
import com.example.kursach.api.entity.User;
import com.example.kursach.api.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.Locale;

import static com.example.kursach.api.service.ServiceException.Reason.INVALID_INPUT;
import static com.example.kursach.api.service.ServiceException.Reason.NOT_FOUND;
import static com.example.kursach.api.service.ServiceException.Reason.PAYLOAD_TOO_LARGE;
import static com.example.kursach.api.service.ServiceException.Reason.UNSUPPORTED_MEDIA_TYPE;

@Service
public class UserProfileService {
    private static final int MAX_PHOTO_BYTES = 5 * 1024 * 1024;
    private static final String JPEG = "image/jpeg";
    private static final String PNG = "image/png";
    private static final String WEBP = "image/webp";

    private final UserRepository users;

    public UserProfileService(UserRepository users) {
        this.users = users;
    }

    public UserProfileResponseDto getProfile(long userId) {
        User profile = users.findById(userId).orElseThrow(UserProfileService::profileNotFound);
        return new UserProfileResponseDto(profile.getId(), profile.getSurname(), profile.getFirstName(),
                profile.getPatronymic(), profile.getBirthDate(), profile.getUsername(), profile.getPhone(),
                profile.getEmail(), profile.getAbout(), profile.getClientNotes(), profile.hasPhoto());
    }

    public void updateProfile(long userId, ProfileUpdateRequestDto request) {
        int updated = users.updateProfile(userId, request.surname().trim(), request.firstName().trim(),
                cleanOptional(request.patronymic()), cleanOptional(request.about()), cleanOptional(request.clientNotes()));
        if (updated == 0) requireUser(userId);
    }

    public ProfilePhotoDto getPhoto(long userId) {
        UserRepository.ProfilePhoto photo = users.findProfilePhoto(userId)
                .orElseThrow(UserProfileService::profileNotFound);
        byte[] bytes = photo.getPhotoBytes();
        if (bytes == null || bytes.length == 0) {
            throw new ServiceException(NOT_FOUND, "Фото профиля не выбрано");
        }
        return new ProfilePhotoDto(bytes, photo.getContentType());
    }

    public void savePhoto(long userId, String contentType, byte[] bytes) {
        requireUser(userId);
        if (bytes == null || bytes.length == 0) {
            throw new ServiceException(INVALID_INPUT, "Выберите изображение");
        }
        if (bytes.length > MAX_PHOTO_BYTES) {
            throw new ServiceException(PAYLOAD_TOO_LARGE, "Фото должно быть меньше 5 МБ");
        }
        String normalizedType = contentType == null ? "" : contentType.split(";", 2)[0]
                .trim().toLowerCase(Locale.ROOT);
        if (!JPEG.equals(normalizedType) && !PNG.equals(normalizedType) && !WEBP.equals(normalizedType)) {
            throw new ServiceException(UNSUPPORTED_MEDIA_TYPE, "Поддерживаются JPEG, PNG и WebP");
        }
        if (!hasMatchingImageSignature(bytes, normalizedType)) {
            throw new ServiceException(INVALID_INPUT, "Файл не является изображением выбранного типа");
        }
        users.updateProfilePhoto(userId, bytes, normalizedType);
    }

    private void requireUser(long userId) {
        if (!users.existsById(userId)) throw profileNotFound();
    }

    private static ServiceException profileNotFound() {
        return new ServiceException(NOT_FOUND, "Анкета не найдена");
    }

    private boolean hasMatchingImageSignature(byte[] bytes, String contentType) {
        if (JPEG.equals(contentType)) {
            return bytes.length >= 3 && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
        }
        if (PNG.equals(contentType)) {
            return bytes.length >= 8 && (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
        }
        return WEBP.equals(contentType) && bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String cleanOptional(String value) {
        return isBlank(value) ? null : value.trim();
    }
}
