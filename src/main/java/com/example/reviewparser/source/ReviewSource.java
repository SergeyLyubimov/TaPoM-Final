package com.example.reviewparser.source;

import com.example.reviewparser.model.Review;

import java.util.List;

public interface ReviewSource {
    boolean supports(String url);

    String type();

    List<Review> parse(String url);
}
