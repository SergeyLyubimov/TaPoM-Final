package com.example.reviewparser.service;

import com.example.reviewparser.model.Review;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ReviewStorage {

    private final JdbcTemplate jdbc;

    public ReviewStorage(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void save(List<Review> reviews) {
        jdbc.batchUpdate("""
                insert into reviews (author, text, rating, review_date, source_url, source_type, collected_at)
                values (?, ?, ?, ?, ?, ?, ?)
                """, reviews, 100, (ps, review) -> {
            ps.setString(1, review.getAuthor());
            ps.setString(2, review.getText());
            ps.setObject(3, review.getRating());
            ps.setObject(4, review.getReviewDate());
            ps.setString(5, review.getSourceUrl());
            ps.setString(6, review.getSourceType());
            ps.setObject(7, review.getCollectedAt());
        });
    }
}
