package com.example.kursach.api.repository;

import com.example.kursach.api.entity.WorkChat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WorkChatRepository extends JpaRepository<WorkChat, Long> {
    List<WorkChat> findByWorker_IdOrderByUpdatedAtDescIdDesc(long workerId);

    List<WorkChat> findByEmployer_IdOrderByUpdatedAtDescIdDesc(long employerId);

    Optional<WorkChat> findByOrder_IdAndWorker_Id(long orderId, long workerId);
}
