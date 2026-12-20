package com.example.kursach.api.controller;

import com.example.kursach.api.dto.ChatMessageDto;
import com.example.kursach.api.dto.ChatSummaryDto;
import com.example.kursach.api.dto.MessageRequestDto;
import com.example.kursach.api.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import java.util.List;

@RestController
@RequestMapping("/api/chats")
public class ChatController {
    private final ChatService chats;

    public ChatController(ChatService chats) {
        this.chats = chats;
    }

    @GetMapping
    public List<ChatSummaryDto> list(
            @SessionAttribute(name = AuthController.AUTHENTICATED_USER_ID, required = false) Long userId) {
        return chats.list(userId);
    }

    @GetMapping("/{chatId}/messages")
    public List<ChatMessageDto> messages(
            @SessionAttribute(name = AuthController.AUTHENTICATED_USER_ID, required = false) Long userId,
            @PathVariable long chatId) {
        return chats.messages(userId, chatId);
    }

    @PostMapping("/{chatId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public void send(
            @SessionAttribute(name = AuthController.AUTHENTICATED_USER_ID, required = false) Long userId,
            @PathVariable long chatId,
            @Valid @RequestBody MessageRequestDto request) {
        chats.send(userId, chatId, request.text());
    }
}
