package com.example.kursach.api.repository;

import com.example.kursach.api.entity.ChatMessage;
import com.example.kursach.api.entity.WorkChat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    // История от старых сообщений к новым.
    @Query("select m from ChatMessage m where m.chat = :chat order by m.createdAt, m.id")
    List<ChatMessage> getMessages(@Param("chat") WorkChat chat);
}
