package com.example.reviewparser;

import com.example.reviewparser.service.PageFetcher;
import com.example.reviewparser.service.ReviewParsingService;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static org.awaitility.Awaitility.await;

@AutoConfigureObservability
@SpringBootTest(properties = {"app.seed.enabled=false", "management.tracing.enabled=false"})
class ParserMetricsTests {

    @Autowired ReviewParsingService parser;
    @Autowired com.example.reviewparser.repository.ReviewRepository repository;
    @Autowired MeterRegistry meters;
    @MockBean PageFetcher fetcher;

    @Test
    void countsCompletedTasksAndCommittedRows() {
        when(fetcher.fetchHtml("http://test/ok")).thenReturn("<div class='review'><p>OK</p></div>");
        when(fetcher.fetchHtml("http://test/empty")).thenReturn("");
        when(fetcher.fetchHtml("http://test/error")).thenThrow(new IllegalStateException("Test failure"));
        when(fetcher.fetchHtml("http://test/rollback")).thenReturn(
                "<div class='review'><p>OK</p></div><div class='review'><b class='author'>"
                        + "x".repeat(256) + "</b><p>Invalid</p></div>");
        long before = repository.count();
        parser.submit(List.of("http://test/ok", "http://test/empty", "http://test/error", "http://test/rollback"));
        parser.drainQueueAndParse();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            for (String outcome : List.of("success", "empty", "error")) {
                assertEquals(outcome.equals("error") ? 2.0 : 1.0, meters.get("parser.tasks").tag("outcome", outcome).counter().count());
            }
            assertEquals(1.0, meters.get("parser.reviews.saved").counter().count());
            assertEquals(before + 1, repository.count());
            assertEquals(1L, parser.stats().get("totalReviewsSaved"));
            assertEquals(0, parser.stats().get("tasksInFlight"));
            assertEquals(0, parser.queueSize());
            assertEquals(4L, meters.get("parser.queue.wait").timer().count());
            assertEquals(4L, meters.find("parser.duration").timers().stream().mapToLong(t -> t.count()).sum());
        });
    }
}
