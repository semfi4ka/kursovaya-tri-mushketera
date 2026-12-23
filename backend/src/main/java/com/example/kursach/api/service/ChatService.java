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
import java.util.ArrayList;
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

    // Отклик на вакансию. Возвращаем номер диалога.
    @Transactional
    public long apply(Long userId, long orderId, String text) {
        User worker = getUser(userId);
        if (worker.getRole() != UserRole.USER) {
            throw new ServiceException(FORBIDDEN, "Работодатель не может откликаться на вакансии");
        }

        Order order = orders.findActiveForUpdate(orderId).orElse(null);
        if (order == null) {
            throw new ServiceException(NOT_FOUND, "Вакансия не найдена");
        }

        User employer = order.getEmployer();
        if (employer == null || employer.getRole() != UserRole.EMPLOYER) {
            throw new ServiceException(CONFLICT, "У этой вакансии нет работодателя для переписки");
        }

        // Повторный отклик открывает уже созданный чат.
        WorkChat existingChat = chats.findByOrderAndWorker(order, worker);
        if (existingChat != null) {
            return existingChat.getId();
        }

        LocalDateTime now = LocalDateTime.now();
        WorkChat chat = new WorkChat(order, worker, employer, now);
        chats.save(chat);

        ChatMessage firstMessage = new ChatMessage(chat, worker, text.strip(), now);
        messages.save(firstMessage);

        chat.setWorkerLastReadMessageId(firstMessage.getId());
        return chat.getId();
    }

    // Список диалогов текущего пользователя.
    @Transactional(readOnly = true)
    public List<ChatSummaryDto> getChats(Long userId) {
        User user = getUser(userId);
        List<ChatSummaryDto> result = new ArrayList<>();
        for (WorkChat chat : chats.getChats(user)) {
            result.add(getSummary(chat, userId));
        }
        return result;
    }

    // Для одной строки списка нужны собеседник, последний текст и отметка о новых сообщениях.
    private ChatSummaryDto getSummary(WorkChat chat, Long userId) {
        User partner;
        long lastReadId;
        if (chat.getWorker().getId().equals(userId)) {
            partner = chat.getEmployer();
            lastReadId = chat.getWorkerLastReadMessageId();
        } else {
            partner = chat.getWorker();
            lastReadId = chat.getEmployerLastReadMessageId();
        }

        String lastText = "";
        boolean unread = false;
        for (ChatMessage message : messages.getMessages(chat)) {
            lastText = message.getText();
            boolean incoming = message.getSender().getId().equals(partner.getId());
            if (incoming && message.getId() > lastReadId) {
                unread = true;
            }
        }

        String name = partner.getFirstName() + " " + partner.getSurname();
        return new ChatSummaryDto(chat.getId(), chat.getOrder().getTitle(), name,
                lastText, chat.getUpdatedAt(), unread);
    }

    // При загрузке истории отмечаем её прочитанной для того, кто открыл чат.
    @Transactional
    public List<ChatMessageDto> getMessages(Long userId, long chatId) {
        User user = getUser(userId);
        WorkChat chat = getChat(user, chatId);
        List<ChatMessage> history = messages.getMessages(chat);

        List<ChatMessageDto> result = new ArrayList<>();
        for (ChatMessage message : history) {
            User sender = message.getSender();
            String name = sender.getFirstName() + " " + sender.getSurname();
            ChatMessageDto dto = new ChatMessageDto(message.getId(), sender.getId(),
                    name, message.getText(), message.getCreatedAt());
            result.add(dto);
        }

        if (!history.isEmpty()) {
            ChatMessage lastMessage = history.get(history.size() - 1);
            if (chat.getWorker().getId().equals(userId)) {
                chat.setWorkerLastReadMessageId(lastMessage.getId());
            } else {
                chat.setEmployerLastReadMessageId(lastMessage.getId());
            }
        }
        return result;
    }

    // Отправка сообщения в существующий чат.
    @Transactional
    public void sendMessage(Long userId, long chatId, String text) {
        User sender = getUser(userId);
        WorkChat chat = getChat(sender, chatId);
        LocalDateTime now = LocalDateTime.now();

        ChatMessage message = new ChatMessage(chat, sender, text.strip(), now);
        messages.save(message);
        chat.setUpdatedAt(now);
    }

    // Читать и писать могут только два участника чата.
    private WorkChat getChat(User user, long chatId) {
        WorkChat chat = chats.findById(chatId).orElse(null);
        if (chat == null) {
            throw new ServiceException(NOT_FOUND, "Чат не найден");
        }

        boolean isWorker = chat.getWorker().getId().equals(user.getId());
        boolean isEmployer = chat.getEmployer().getId().equals(user.getId());
        if (isWorker || isEmployer) {
            return chat;
        }
        throw new ServiceException(FORBIDDEN, "Нет доступа к этому чату");
    }

    // Номер пользователя берём из серверной сессии.
    private User getUser(Long userId) {
        User user = null;
        if (userId != null) {
            user = users.findById(userId).orElse(null);
        }
        if (user == null) {
            throw new ServiceException(UNAUTHORIZED, "Войдите в аккаунт");
        }
        return user;
    }
}
