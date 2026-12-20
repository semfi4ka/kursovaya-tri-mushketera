package com.example.kursach.api.service;

import com.example.kursach.api.dto.ProfileUpdateRequestDto;
import com.example.kursach.api.dto.ProfilePhotoDto;
import com.example.kursach.api.dto.UserProfileResponseDto;
import com.example.kursach.api.entity.User;
import com.example.kursach.api.repository.UserRepository;
import org.springframework.stereotype.Service;

import static com.example.kursach.api.service.ServiceException.Reason.NOT_FOUND;

@Service
public class UserProfileService {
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
        String normalizedType = ImageValidation.validate(contentType, bytes);
        users.updateProfilePhoto(userId, bytes, normalizedType);
    }

    private void requireUser(long userId) {
        if (!users.existsById(userId)) throw profileNotFound();
    }

    private static ServiceException profileNotFound() {
        return new ServiceException(NOT_FOUND, "Анкета не найдена");
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String cleanOptional(String value) {
        return isBlank(value) ? null : value.trim();
    }
}
