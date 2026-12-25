package com.example.reviewparser.config;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class ParserMetrics {

    private final MeterRegistry registry;
    private final Counter saved;
    private final Timer queueWait;

    public ParserMetrics(MeterRegistry registry) {
        this.registry = registry;
        saved = registry.counter("parser.reviews.saved");
        queueWait = registry.timer("parser.queue.wait");
        for (String outcome : new String[]{"success", "empty", "error"}) {
            registry.counter("parser.tasks", "outcome", outcome);
        }
    }

    public void trackQueue(AtomicInteger pending) {
        registry.gauge("parser.queue.size", pending);
    }

    public void recordWait(long nanos) {
        queueWait.record(nanos, TimeUnit.NANOSECONDS);
    }

    public void recordResult(String outcome, int count) {
        registry.counter("parser.tasks", "outcome", outcome).increment();
        if (count > 0) {
            saved.increment(count);
        }
    }
}
