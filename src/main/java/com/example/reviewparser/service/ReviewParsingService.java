package com.example.reviewparser.service;

import com.example.reviewparser.config.ParserMetrics;
import com.example.reviewparser.model.Review;
import com.example.reviewparser.source.ReviewSource;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

@Service
public class ReviewParsingService {

    private static final Logger log = LoggerFactory.getLogger(ReviewParsingService.class);

    private final ThreadPoolExecutor parsingExecutor;
    private final ReviewStorage storage;
    private final List<ReviewSource> sources;
    private final ObservationRegistry registry;
    private final ParserMetrics metrics;
    private final Queue<Task> pendingUrls = new ConcurrentLinkedQueue<>();
    private final AtomicInteger pending = new AtomicInteger();
    private final AtomicLong totalSaved = new AtomicLong();
    private final AtomicInteger processedUrls = new AtomicInteger();
    private final AtomicInteger inFlight = new AtomicInteger();
    private final Map<String, AtomicLong> countsBySource = new ConcurrentHashMap<>();
    private final Map<String, String> lastOutcome = new ConcurrentHashMap<>();

    private record Task(String url, Observation parent, long submitted) {}
    private record Result(String outcome, int saved) {}

    public ReviewParsingService(@Qualifier("parsingExecutor") ThreadPoolExecutor parsingExecutor,
                                ReviewStorage storage, List<ReviewSource> sources,
                                ObservationRegistry registry, ParserMetrics metrics) {
        this.parsingExecutor = parsingExecutor;
        this.storage = storage;
        this.sources = sources;
        this.registry = registry;
        this.metrics = metrics;
        metrics.trackQueue(pending);
    }

    public int submit(List<String> urls) {
        int accepted = 0;
        for (String url : urls) {
            if (url != null && !url.isBlank()) {
                pending.incrementAndGet();
                pendingUrls.offer(new Task(url.trim(), registry.getCurrentObservation(), System.nanoTime()));
                accepted++;
            }
        }
        return accepted;
    }

    public int drainQueueAndParse() {
        int launched = 0;
        Task next;
        while ((next = pendingUrls.poll()) != null) {
            Task task = next;
            inFlight.incrementAndGet();
            pending.decrementAndGet();
            parsingExecutor.execute(() -> {
                try {
                    parseAndStore(task);
                } finally {
                    inFlight.decrementAndGet();
                }
            });
            launched++;
        }
        return launched;
    }

    private void parseAndStore(Task task) {
        long start = System.nanoTime();
        Observation observation = Observation.createNotStarted("parser.duration", registry)
                .parentObservation(task.parent()).start();
        try (Observation.Scope scope = observation.openScope()) {
            long wait = start - task.submitted();
            metrics.recordWait(wait);
            log.info("stage=queue durationMs={}", wait / 1_000_000);
            Result result;
            try {
                result = process(task.url());
            } catch (Exception e) {
                observation.error(e);
                log.warn("Parsing failed", e);
                lastOutcome.put(task.url(), "error");
                result = new Result("error", 0);
            }
            observation.lowCardinalityKeyValue("outcome", result.outcome());
            metrics.recordResult(result.outcome(), result.saved());
            processedUrls.incrementAndGet();
            log.info("stage=total outcome={} saved={} durationMs={}", result.outcome(), result.saved(),
                    (System.nanoTime() - start) / 1_000_000);
        } finally {
            observation.stop();
        }
    }

    private Result process(String url) {
        for (ReviewSource source : sources) {
            if (!source.supports(url)) continue;
            List<Review> reviews = stage("parser.extract", () -> source.parse(url));
            if (reviews.isEmpty()) continue;
            int count = stage("parser.store", () -> {
                storage.save(reviews);
                return reviews.size();
            });
            totalSaved.addAndGet(count);
            String type = reviews.get(0).getSourceType();
            countsBySource.computeIfAbsent(type, k -> new AtomicLong()).addAndGet(count);
            lastOutcome.put(url, type + ": " + count + " reviews");
            return new Result("success", count);
        }
        lastOutcome.put(url, "no reviews");
        return new Result("empty", 0);
    }

    private <T> T stage(String name, Supplier<T> action) {
        long start = System.nanoTime();
        try {
            return Observation.createNotStarted(name, registry).observe(action);
        } finally {
            log.info("stage={} durationMs={}", name, (System.nanoTime() - start) / 1_000_000);
        }
    }

    public Map<String, Object> stats() {
        Map<String, Object> status = new HashMap<>();
        status.put("totalReviewsSaved", totalSaved.get());
        status.put("urlsProcessed", processedUrls.get());
        status.put("urlsPendingInQueue", queueSize());
        status.put("tasksInFlight", inFlight.get());
        status.put("poolSize", parsingExecutor.getPoolSize());
        status.put("activeThreads", parsingExecutor.getActiveCount());
        Map<String, Long> bySource = new HashMap<>();
        countsBySource.forEach((k, v) -> bySource.put(k, v.get()));
        status.put("reviewsBySource", bySource);
        status.put("urlOutcomes", new HashMap<>(lastOutcome));
        return status;
    }

    public int queueSize() {
        return pending.get();
    }
}

