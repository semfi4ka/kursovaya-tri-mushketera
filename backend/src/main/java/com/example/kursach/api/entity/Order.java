package com.example.kursach.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Formula;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "orders")
public class Order {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "published_on", nullable = false)
    private LocalDate publishedOn;

    @Column(name = "is_new", nullable = false)
    private boolean newOrder;

    @Column(nullable = false)
    private boolean deleted;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(length = 100)
    private String city;

    @Enumerated(EnumType.STRING)
    @Column(name = "work_mode", nullable = false)
    private WorkMode workMode;

    @Column
    private Integer payout;

    @Column(precision = 8, scale = 6)
    private BigDecimal latitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "search_keywords", nullable = false, length = 255)
    private String searchKeywords = "";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employer_id")
    private User employer;

    @Formula("employer_id IS NOT NULL")
    private boolean employerAvailable;

    @Column(name = "submission_id", length = 36)
    private String submissionId;

    @Formula("image is not null")
    private boolean hasImage;

    public Order() {
    }

    public Order(LocalDate publishedOn, String title, String description, String city,
                 WorkMode workMode, Integer payout, User employer, String submissionId) {
        this.publishedOn = publishedOn;
        this.newOrder = true;
        revise(title, description, city, workMode, payout);
        this.employer = employer;
        this.submissionId = submissionId;
    }

    public void revise(String title, String description, String city, WorkMode workMode, Integer payout) {
        if (workMode != WorkMode.ON_SITE || !java.util.Objects.equals(this.city, city)) {
            latitude = null;
            longitude = null;
        }
        this.title = title;
        this.description = description;
        this.city = city;
        this.workMode = workMode;
        this.payout = payout;
    }

    public Long getId() {
        return id;
    }

    public void markDeleted() {
        deleted = true;
    }

    public LocalDate getPublishedOn() {
        return publishedOn;
    }

    public boolean isNewOrder() {
        return newOrder;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getCity() {
        return city;
    }

    public WorkMode getWorkMode() {
        return workMode;
    }

    public Integer getPayout() {
        return payout;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public String getSearchKeywords() {
        return searchKeywords;
    }

    public boolean hasImage() {
        return hasImage;
    }

    public boolean hasEmployer() {
        return employerAvailable;
    }

    public User getEmployer() {
        return employer;
    }
}
