package com.example.kursach.api.controller;

import com.example.kursach.api.dto.ProfileUpdateRequestDto;
import com.example.kursach.api.dto.ProfilePhotoDto;
import com.example.kursach.api.dto.UserProfileResponseDto;
import com.example.kursach.api.service.UserProfileService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/{userId}/profile")
public class UserProfileController {
    private final UserProfileService profiles;

    public UserProfileController(UserProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public UserProfileResponseDto getProfile(@PathVariable long userId) {
        return profiles.getProfile(userId);
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateProfile(@PathVariable long userId, @Valid @RequestBody ProfileUpdateRequestDto request) {
        profiles.updateProfile(userId, request);
    }

    @GetMapping("/photo")
    public ResponseEntity<byte[]> getPhoto(@PathVariable long userId) {
        ProfilePhotoDto photo = profiles.getPhoto(userId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .body(photo.bytes());
    }

    @PutMapping("/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void savePhoto(
            @PathVariable long userId,
            @RequestHeader(value = HttpHeaders.CONTENT_TYPE, required = false) String contentType,
            @RequestBody(required = false) byte[] bytes) {
        profiles.savePhoto(userId, contentType, bytes);
    }
}
