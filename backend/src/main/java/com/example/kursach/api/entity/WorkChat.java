package com.example.kursach.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "work_chats")
public class WorkChat {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "worker_id", nullable = false)
    private User worker;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employer_id", nullable = false)
    private User employer;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "worker_last_read_message_id", nullable = false)
    private long workerLastReadMessageId;

    @Column(name = "employer_last_read_message_id", nullable = false)
    private long employerLastReadMessageId;

    public WorkChat() {
    }

    public WorkChat(Order order, User worker, User employer, LocalDateTime updatedAt) {
        this.order = order;
        this.worker = worker;
        this.employer = employer;
        this.updatedAt = updatedAt;
    }

    public Long getId() {
        return id;
    }

    public Order getOrder() {
        return order;
    }

    public User getWorker() {
        return worker;
    }

    public User getEmployer() {
        return employer;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public long getWorkerLastReadMessageId() {
        return workerLastReadMessageId;
    }

    public void setWorkerLastReadMessageId(long workerLastReadMessageId) {
        this.workerLastReadMessageId = workerLastReadMessageId;
    }

    public long getEmployerLastReadMessageId() {
        return employerLastReadMessageId;
    }

    public void setEmployerLastReadMessageId(long employerLastReadMessageId) {
        this.employerLastReadMessageId = employerLastReadMessageId;
    }
}
