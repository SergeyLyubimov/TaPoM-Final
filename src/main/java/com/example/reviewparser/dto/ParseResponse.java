package com.example.reviewparser.dto;

import java.util.List;

public class ParseResponse {

    private String message;
    private List<String> acceptedUrls;
    private int queuedTasks;

    public ParseResponse(String message, List<String> acceptedUrls, int queuedTasks) {
        this.message = message;
        this.acceptedUrls = acceptedUrls;
        this.queuedTasks = queuedTasks;
    }

    public String getMessage() {
        return message;
    }

    public List<String> getAcceptedUrls() {
        return acceptedUrls;
    }

    public int getQueuedTasks() {
        return queuedTasks;
    }
}
