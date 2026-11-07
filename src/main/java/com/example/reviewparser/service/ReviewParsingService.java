package com.example.reviewparser.service;

import com.example.reviewparser.model.Review;
import com.example.reviewparser.repository.ReviewRepository;
import com.example.reviewparser.source.ReviewSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class ReviewParsingService {

    private static final Logger log = LoggerFactory.getLogger(ReviewParsingService.class);

    private final ThreadPoolExecutor parsingExecutor;
    private final ReviewRepository repository;
    private final List<ReviewSource> sources;

    private final Queue<String> pendingUrls = new ConcurrentLinkedQueue<>();
    private final AtomicLong totalSaved = new AtomicLong();
    private final AtomicInteger processedUrls = new AtomicInteger();
    private final AtomicInteger inFlight = new AtomicInteger();
    private final Map<String, AtomicLong> countsBySource = new ConcurrentHashMap<>();
    private final Map<String, String> lastOutcome = new ConcurrentHashMap<>();

    public ReviewParsingService(@Qualifier("parsingExecutor") ThreadPoolExecutor parsingExecutor,
                                ReviewRepository repository,
                                List<ReviewSource> sources) {
        this.parsingExecutor = parsingExecutor;
        this.repository = repository;
        this.sources = sources;
    }

    public int submit(List<String> urls) {
        int accepted = 0;
        for (String url : urls) {
            if (url != null && !url.isBlank()) {
                pendingUrls.offer(url.trim());
                accepted++;
            }
        }
        log.info("Accepted {} URL(s); queue size now {}", accepted, pendingUrls.size());
        return accepted;
    }

    public int drainQueueAndParse() {
        int launched = 0;
        String url;
        while ((url = pendingUrls.poll()) != null) {
            final String target = url;
            inFlight.incrementAndGet();
            parsingExecutor.submit(() -> {
                try {
                    parseAndStore(target);
                } catch (Exception e) {
                    log.error("Parsing task failed for {}: {}", target, e.getMessage(), e);
                    lastOutcome.put(target, "error: " + e.getMessage());
                } finally {
                    inFlight.decrementAndGet();
                }
            });
            launched++;
        }
        if (launched > 0) {
            log.info("Scheduler dispatched {} parsing task(s) to the executor.", launched);
        }
        return launched;
    }

    public void parseAndStore(String url) {
        List<Review> extracted = List.of();
        String winner = null;

        for (ReviewSource source : sources) {
            if (!source.supports(url)) continue;
            List<Review> found = source.parse(url);
            if (!found.isEmpty()) {
                extracted = found;
                winner = source.type();
                log.info("Source '{}' extracted {} review(s) from {} [thread {}]",
                        winner, found.size(), url, Thread.currentThread().getName());
                break;
            }
        }

        if (!extracted.isEmpty()) {
            repository.saveAll(extracted);
            totalSaved.addAndGet(extracted.size());
            countsBySource.computeIfAbsent(winner, k -> new AtomicLong()).addAndGet(extracted.size());
            lastOutcome.put(url, winner + ": " + extracted.size() + " reviews");
        } else {
            lastOutcome.put(url, "no reviews (site empty or bot-protected)");
            log.info("No reviews parsed for {} (site empty or bot-protected).", url);
        }
        processedUrls.incrementAndGet();
    }

    public Map<String, Object> stats() {
        Map<String, Object> s = new ConcurrentHashMap<>();
        s.put("totalReviewsSaved", totalSaved.get());
        s.put("urlsProcessed", processedUrls.get());
        s.put("urlsPendingInQueue", pendingUrls.size());
        s.put("tasksInFlight", inFlight.get());
        s.put("poolSize", parsingExecutor.getPoolSize());
        s.put("activeThreads", parsingExecutor.getActiveCount());
        Map<String, Long> bySource = new ConcurrentHashMap<>();
        countsBySource.forEach((k, v) -> bySource.put(k, v.get()));
        s.put("reviewsBySource", bySource);
        s.put("urlOutcomes", new ConcurrentHashMap<>(lastOutcome));
        return s;
    }

    public int queueSize() {
        return pendingUrls.size();
    }
}
