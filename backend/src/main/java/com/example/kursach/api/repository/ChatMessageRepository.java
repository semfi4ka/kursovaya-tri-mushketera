package com.example.kursach.api.repository;

import com.example.kursach.api.entity.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    List<ChatMessage> findByChat_IdOrderByCreatedAtAscIdAsc(long chatId);

    Optional<ChatMessage> findFirstByChat_IdOrderByCreatedAtDescIdDesc(long chatId);

    @Query("SELECT COUNT(message) FROM ChatMessage message WHERE message.chat.id = :chatId "
            + "AND message.id > :lastReadMessageId AND message.sender.id <> :userId")
    long countUnread(@Param("chatId") long chatId,
                     @Param("lastReadMessageId") long lastReadMessageId,
                     @Param("userId") long userId);
}
