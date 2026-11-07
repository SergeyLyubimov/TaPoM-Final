package com.example.reviewparser.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public class ParseRequest {

    @NotEmpty(message = "At least one URL must be provided")
    private List<String> urls;

    public List<String> getUrls() {
        return urls;
    }

    public void setUrls(List<String> urls) {
        this.urls = urls;
    }
}
