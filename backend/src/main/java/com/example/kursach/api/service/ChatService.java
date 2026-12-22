package com.example.kursach.api.service;

import com.example.kursach.api.dto.ChatMessageDto;
import com.example.kursach.api.dto.ChatSummaryDto;
import com.example.kursach.api.entity.ChatMessage;
import com.example.kursach.api.entity.Order;
import com.example.kursach.api.entity.User;
import com.example.kursach.api.entity.UserRole;
import com.example.kursach.api.entity.WorkChat;
import com.example.kursach.api.repository.ChatMessageRepository;
import com.example.kursach.api.repository.OrderRepository;
import com.example.kursach.api.repository.UserRepository;
import com.example.kursach.api.repository.WorkChatRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static com.example.kursach.api.service.ServiceException.Reason.CONFLICT;
import static com.example.kursach.api.service.ServiceException.Reason.FORBIDDEN;
import static com.example.kursach.api.service.ServiceException.Reason.NOT_FOUND;
import static com.example.kursach.api.service.ServiceException.Reason.UNAUTHORIZED;

@Service
public class ChatService {
    private final WorkChatRepository chats;
    private final ChatMessageRepository messages;
    private final OrderRepository orders;
    private final UserRepository users;

    public ChatService(WorkChatRepository chats, ChatMessageRepository messages,
                       OrderRepository orders, UserRepository users) {
        this.chats = chats;
        this.messages = messages;
        this.orders = orders;
        this.users = users;
    }

    @Transactional
    public long apply(Long userId, long orderId, String text) {
        User worker = requireUser(userId);
        if (worker.getRole() != UserRole.USER) {
            throw new ServiceException(FORBIDDEN, "Работодатель не может откликаться на вакансии");
        }
        Order order = orders.findActiveForUpdate(orderId)
                .orElseThrow(() -> new ServiceException(NOT_FOUND, "Вакансия не найдена"));
        User employer = order.getEmployer();
        if (employer == null || employer.getRole() != UserRole.EMPLOYER) {
            throw new ServiceException(CONFLICT, "У этой вакансии нет работодателя для переписки");
        }

        WorkChat chat = chats.findByOrder_IdAndWorker_Id(orderId, worker.getId()).orElse(null);
        if (chat != null) return chat.getId();

        LocalDateTime now = LocalDateTime.now();
        chat = chats.saveAndFlush(new WorkChat(order, worker, employer, now));
        ChatMessage firstMessage = messages.saveAndFlush(new ChatMessage(chat, worker, text.strip(), now));
        chat.setWorkerLastReadMessageId(firstMessage.getId());
        return chat.getId();
    }

    @Transactional(readOnly = true)
    public List<ChatSummaryDto> list(Long userId) {
        User user = requireUser(userId);
        List<WorkChat> userChats = user.getRole() == UserRole.EMPLOYER
                ? chats.findByEmployer_IdOrderByUpdatedAtDescIdDesc(userId)
                : chats.findByWorker_IdOrderByUpdatedAtDescIdDesc(userId);
        return userChats.stream().map(chat -> {
            User participant = user.getRole() == UserRole.EMPLOYER ? chat.getWorker() : chat.getEmployer();
            String name = participant.getFirstName() + " " + participant.getSurname();
            String preview = messages.findFirstByChat_IdOrderByCreatedAtDescIdDesc(chat.getId())
                    .map(ChatMessage::getText).orElse("");
            long lastReadMessageId = user.getRole() == UserRole.EMPLOYER
                    ? chat.getEmployerLastReadMessageId() : chat.getWorkerLastReadMessageId();
            boolean unread = messages.countUnread(chat.getId(), lastReadMessageId, userId) > 0;
            return new ChatSummaryDto(chat.getId(), chat.getOrder().getTitle(), name,
                    preview, chat.getUpdatedAt(), unread);
        }).toList();
    }

    @Transactional
    public List<ChatMessageDto> messages(Long userId, long chatId) {
        WorkChat chat = requireParticipant(userId, chatId);
        List<ChatMessage> chatMessages = messages.findByChat_IdOrderByCreatedAtAscIdAsc(chat.getId());
        if (!chatMessages.isEmpty()) {
            long lastReadMessageId = chatMessages.get(chatMessages.size() - 1).getId();
            if (chat.getWorker().getId().equals(userId)) {
                chat.setWorkerLastReadMessageId(lastReadMessageId);
            } else {
                chat.setEmployerLastReadMessageId(lastReadMessageId);
            }
        }
        return chatMessages.stream()
                .map(message -> new ChatMessageDto(message.getId(), message.getSender().getId(),
                        message.getSender().getFirstName() + " " + message.getSender().getSurname(),
                        message.getText(), message.getCreatedAt()))
                .toList();
    }

    @Transactional
    public void send(Long userId, long chatId, String text) {
        User sender = requireUser(userId);
        WorkChat chat = requireParticipant(sender.getId(), chatId);
        LocalDateTime now = LocalDateTime.now();
        messages.save(new ChatMessage(chat, sender, text.strip(), now));
        chat.setUpdatedAt(now);
    }

    private WorkChat requireParticipant(Long userId, long chatId) {
        User user = requireUser(userId);
        WorkChat chat = chats.findById(chatId)
                .orElseThrow(() -> new ServiceException(NOT_FOUND, "Чат не найден"));
        if (!chat.getWorker().getId().equals(user.getId())
                && !chat.getEmployer().getId().equals(user.getId())) {
            throw new ServiceException(FORBIDDEN, "Нет доступа к этому чату");
        }
        return chat;
    }

    private User requireUser(Long userId) {
        if (userId == null) throw new ServiceException(UNAUTHORIZED, "Войдите в аккаунт");
        return users.findById(userId)
                .orElseThrow(() -> new ServiceException(UNAUTHORIZED, "Войдите в аккаунт"));
    }
}
