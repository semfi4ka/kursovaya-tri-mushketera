package com.example.kursach.api.service;

import com.example.kursach.api.dto.AuthResponseDto;
import com.example.kursach.api.dto.LoginRequestDto;
import com.example.kursach.api.dto.RegisterRequestDto;
import com.example.kursach.api.entity.User;
import com.example.kursach.api.entity.UserRole;
import com.example.kursach.api.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.Locale;

import static com.example.kursach.api.service.ServiceException.Reason.CONFLICT;
import static com.example.kursach.api.service.ServiceException.Reason.UNAUTHORIZED;

@Service
public class AuthService {
    private static final String DUPLICATE_ACCOUNT = "Логин или email уже зарегистрированы";
    private static final int MYSQL_DUPLICATE_KEY = 1062;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    public AuthResponseDto register(RegisterRequestDto request, UserRole role) {
        String username = request.username();
        String email = request.email().toLowerCase(Locale.ROOT);
        if (users.existsByUsernameIgnoreCaseOrEmailIgnoreCase(username, email)) {
            throw new ServiceException(CONFLICT, DUPLICATE_ACCOUNT);
        }

        User user = new User(request.surname().trim(), request.firstName().trim(),
                isBlank(request.patronymic()) ? null : request.patronymic().trim(), request.birthDate(),
                username, request.phone(), email, passwordEncoder.encode(request.password()), role);
        try {
            return toResponse(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException failure) {
            if (failure.getMostSpecificCause() instanceof SQLException sql && sql.getErrorCode() == MYSQL_DUPLICATE_KEY) {
                throw new ServiceException(CONFLICT, DUPLICATE_ACCOUNT);
            }
            throw failure;
        }
    }

    public AuthResponseDto login(LoginRequestDto request) {
        String identifier = request.identifier().trim();
        User user = users.findFirstByUsernameIgnoreCaseOrEmailIgnoreCase(identifier, identifier)
                .filter(credentials -> passwordEncoder.matches(request.password(), credentials.getPasswordHash()))
                .orElseThrow(() -> new ServiceException(UNAUTHORIZED, "Неверный логин/email или пароль"));
        return toResponse(user);
    }

    private AuthResponseDto toResponse(User user) {
        return new AuthResponseDto(user.getId(), user.getUsername(), user.getRole());
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
