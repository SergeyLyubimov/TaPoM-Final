package com.example.reviewparser.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;

@Component
public class PageFetcher {

    private static final Logger log = LoggerFactory.getLogger(PageFetcher.class);

    private final WebClient webClient;

    public PageFetcher(WebClient webClient) {
        this.webClient = webClient;
    }

    public String fetchBody(String url, boolean warnFail) {
        try {
            String body = webClient.get()
                    .uri(url)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(10))
                    .block();
            return body == null ? "" : body;
        } catch (Exception e) {
            if (warnFail) {
                log.warn("Fetch failed for '{}': {}", url, e.getMessage());
            }
            return "";
        }
    }

    public String fetchBody(String url) {
        return fetchBody(url, true);
    }

    public String fetchHtml(String url) {
        return fetchBody(url);
    }
}
