package com.example.kursach.api.repository;

import com.example.kursach.api.entity.Order;
import com.example.kursach.api.entity.User;
import com.example.kursach.api.entity.WorkChat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WorkChatRepository extends JpaRepository<WorkChat, Long> {
    // Участник видит свои диалоги, начиная с последнего обновлённого.
    @Query("select c from WorkChat c where c.worker = :user or c.employer = :user " +
            "order by c.updatedAt desc, c.id desc")
    List<WorkChat> getChats(@Param("user") User user);

    WorkChat findByOrderAndWorker(Order order, User worker);
}
