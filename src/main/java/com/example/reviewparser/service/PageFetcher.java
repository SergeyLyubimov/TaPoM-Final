package com.example.reviewparser.service;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;

@Component
public class PageFetcher {

    private static final Logger log = LoggerFactory.getLogger(PageFetcher.class);

    private final WebClient webClient;
    private final ObservationRegistry registry;

    public PageFetcher(WebClient webClient, ObservationRegistry registry) {
        this.webClient = webClient;
        this.registry = registry;
    }

    public String fetchBody(String url, boolean warnFail) {
        try {
            return fetchHtml(url);
        } catch (Exception e) {
            if (warnFail) log.warn("Fetch failed: {}", e.getMessage());
            return "";
        }
    }

    public String fetchBody(String url) {
        return fetchBody(url, true);
    }

    public String fetchHtml(String url) {
        long start = System.nanoTime();
        try {
            return Observation.createNotStarted("parser.fetch", registry).observe(() ->
                    webClient.get()
                            .uri(java.net.URI.create(url))
                            .retrieve()
                            .bodyToMono(String.class)
                            .defaultIfEmpty("")
                            .timeout(Duration.ofSeconds(10))
                            .block());
        } finally {
            log.info("stage=parser.fetch durationMs={}", (System.nanoTime() - start) / 1_000_000);
        }
    }
}
