package com.example.kursach.api.controller;

import com.example.kursach.api.dto.AuthResponseDto;
import com.example.kursach.api.dto.LoginRequestDto;
import com.example.kursach.api.dto.RegisterRequestDto;
import com.example.kursach.api.entity.UserRole;
import com.example.kursach.api.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AuthController {
    static final String AUTHENTICATED_USER_ID = "authenticatedUserId";

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @GetMapping("/health")
    public HealthResponse health() {
        return new HealthResponse("ok");
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponseDto register(@Valid @RequestBody RegisterRequestDto request, HttpServletRequest http) {
        return startSession(http, auth.register(request, UserRole.USER));
    }

    @PostMapping("/auth/register/employer")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponseDto registerEmployer(@Valid @RequestBody RegisterRequestDto request, HttpServletRequest http) {
        return startSession(http, auth.register(request, UserRole.EMPLOYER));
    }

    @PostMapping("/auth/login")
    public AuthResponseDto login(@Valid @RequestBody LoginRequestDto request, HttpServletRequest http) {
        return startSession(http, auth.login(request));
    }

    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest http) {
        HttpSession session = http.getSession(false);
        if (session != null) session.invalidate();
    }

    private AuthResponseDto startSession(HttpServletRequest http, AuthResponseDto account) {
        HttpSession previous = http.getSession(false);
        if (previous != null) previous.invalidate();
        http.getSession(true).setAttribute(AUTHENTICATED_USER_ID, account.userId());
        return account;
    }

    public record HealthResponse(String status) { }
}
