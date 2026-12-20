package com.example.kursach.api.controller;

import com.example.kursach.api.dto.AuthResponseDto;
import com.example.kursach.api.dto.LoginRequestDto;
import com.example.kursach.api.dto.RegisterRequestDto;
import com.example.kursach.api.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponseDto register(@Valid @RequestBody RegisterRequestDto request) {
        return auth.register(request);
    }

    @PostMapping("/auth/login")
    public AuthResponseDto login(@Valid @RequestBody LoginRequestDto request) {
        return auth.login(request);
    }
}
