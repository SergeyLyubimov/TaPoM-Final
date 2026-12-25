package com.example.reviewparser.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "reviews", indexes = {
        @Index(name = "idx_rating", columnList = "rating"),
        @Index(name = "idx_source_rating", columnList = "sourceType, rating DESC, id"),
        @Index(name = "idx_review_date", columnList = "reviewDate, id")
})
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 255)
    private String author;

    @Column(length = 4000)
    private String text;

    private Integer rating;

    private LocalDate reviewDate;

    @Column(length = 1000)
    private String sourceUrl;

    @Column(length = 50)
    private String sourceType;

    private LocalDateTime collectedAt;

    public Review() {
    }

    public Review(String author, String text, Integer rating, LocalDate reviewDate,
                  String sourceUrl, String sourceType, LocalDateTime collectedAt) {
        this.author = author;
        this.text = text;
        this.rating = rating;
        this.reviewDate = reviewDate;
        this.sourceUrl = sourceUrl;
        this.sourceType = sourceType;
        this.collectedAt = collectedAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public Integer getRating() {
        return rating;
    }

    public void setRating(Integer rating) {
        this.rating = rating;
    }

    public LocalDate getReviewDate() {
        return reviewDate;
    }

    public void setReviewDate(LocalDate reviewDate) {
        this.reviewDate = reviewDate;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public String getSourceType() {
        return sourceType;
    }

    public void setSourceType(String sourceType) {
        this.sourceType = sourceType;
    }

    public LocalDateTime getCollectedAt() {
        return collectedAt;
    }

    public void setCollectedAt(LocalDateTime collectedAt) {
        this.collectedAt = collectedAt;
    }
}
