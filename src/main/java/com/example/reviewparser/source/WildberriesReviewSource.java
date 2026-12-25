package com.example.reviewparser.source;

import com.example.reviewparser.model.Review;
import com.example.reviewparser.service.PageFetcher;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

@Component
@Order(10)
public class WildberriesReviewSource implements ReviewSource {

    private static final Logger log = LoggerFactory.getLogger(WildberriesReviewSource.class);
    private static final Pattern NM_PATTERN = Pattern.compile("(\\d{5,})");

    private static final Pattern CATALOG_PATTERN = Pattern.compile("catalog/(\\d{5,})");
    private static final int MAX_PROBE_SHARD = 120;
    private static final int PROBE_CHUNK = 16;

    private final Map<Long, Integer> volToShard = new ConcurrentHashMap<>();

    private final PageFetcher fetcher;
    private final ObservationRegistry registry;
    private final ObjectMapper mapper = new ObjectMapper();
    private final int maxReviews;

    public WildberriesReviewSource(PageFetcher fetcher, ObservationRegistry registry,
                                   @Value("${app.wb.max-reviews:100}") int maxReviews) {
        this.fetcher = fetcher;
        this.registry = registry;
        this.maxReviews = maxReviews;
    }

    @Override
    public boolean supports(String url) {
        if (url == null) return false;
        String u = url.toLowerCase();
        return u.contains("wildberries.") || u.contains("wb.ru");
    }

    @Override
    public List<Review> parse(String url) {
        List<Review> result = new ArrayList<>();

        Long nm = extractNm(url);
        if (nm == null) {
            log.warn("Could not extract article (nm) from WB url: {}", url);
            return result;
        }
        Long imtId = resolveImtId(nm);
        if (imtId == null) {
            log.warn("Could not resolve imt_id for WB nm={}", nm);
            return result;
        }
        JsonNode feedbacks = fetchFeedbacks(imtId);
        if (feedbacks == null || !feedbacks.isArray() || feedbacks.isEmpty()) {
            log.info("WB nm={} (imt={}) has no feedbacks available.", nm, imtId);
            return result;
        }

        LocalDateTime collected = LocalDateTime.now();
        int taken = 0;
        for (JsonNode fb : feedbacks) {
            if (taken >= maxReviews) break;

            String author = text(fb.path("wbUserDetails").path("name"));
            if (author.isBlank()) author = text(fb.path("userName"));
            if (author.isBlank()) author = "Аноним";

            Integer rating = fb.path("productValuation").isNumber()
                    ? fb.path("productValuation").asInt() : null;
            LocalDate date = parseDate(text(fb.path("createdDate")));
            String reviewText = buildText(fb);
            if (reviewText.isBlank() && rating == null) continue;

            result.add(new Review(author,
                    reviewText.length() > 3990 ? reviewText.substring(0, 3990) : reviewText,
                    rating, date, url, "WILDBERRIES", collected));
            taken++;
        }
        log.info("Wildberries: parsed {} real review(s) for nm={} (imt={})",
                result.size(), nm, imtId);
        return result;
    }

    private Long extractNm(String url) {
        Matcher catalog = CATALOG_PATTERN.matcher(url);
        if (catalog.find()) return Long.parseLong(catalog.group(1));
        Matcher m = NM_PATTERN.matcher(url);
        return m.find() ? Long.parseLong(m.group(1)) : null;
    }

    private Long resolveImtId(long nm) {
        long vol = nm / 100_000;
        long part = nm / 1_000;
        String path = String.format("/vol%d/part%d/%d/info/ru/card.json", vol, part, nm);

        Integer cached = volToShard.get(vol);
        if (cached != null) {
            Long imt = fetchImt(String.format("https://basket-%02d.wbbasket.ru%s", cached, path));
            if (imt != null) return imt;
            volToShard.remove(vol, cached);
        }
        Observation parent = registry.getCurrentObservation();
        for (int from = 1; from <= MAX_PROBE_SHARD; from += PROBE_CHUNK) {
            int to = Math.min(from + PROBE_CHUNK - 1, MAX_PROBE_SHARD);
            Card hit = IntStream.rangeClosed(from, to)
                    .parallel()
                    .filter(shard -> cached == null || shard != cached)
                    .mapToObj(shard -> {
                        try (Observation.Scope scope = parent == null ? null : parent.openScope()) {
                            String url = String.format("https://basket-%02d.wbbasket.ru%s", shard, path);
                            return new Card(shard, fetchImt(url));
                        }
                    })
                    .filter(card -> card.imt() != null)
                    .findFirst()
                    .orElse(null);
            if (hit != null) {
                volToShard.put(vol, hit.shard());
                return hit.imt();
            }
        }
        return null;
    }

    private record Card(int shard, Long imt) {}

    private Long fetchImt(String cardUrl) {
        String body = fetcher.fetchBody(cardUrl, false);
        if (body.isBlank()) return null;
        try {
            JsonNode imt = mapper.readTree(body).path("imt_id");
            return imt.isNumber() ? imt.asLong() : null;
        } catch (Exception e) {
            log.warn("Failed to parse WB card.json {}: {}", cardUrl, e.getMessage());
            return null;
        }
    }

    private JsonNode fetchFeedbacks(long imtId) {
        for (String host : new String[]{"feedbacks2", "feedbacks1"}) {
            String body = fetcher.fetchBody(
                    String.format("https://%s.wb.ru/feedbacks/v1/%d", host, imtId));
            if (body.isBlank()) continue;
            try {
                JsonNode root = mapper.readTree(body);
                int count = root.path("feedbackCount").asInt(0);
                JsonNode fbs = root.path("feedbacks");
                if (count > 0 && fbs.isArray() && !fbs.isEmpty()) return fbs;
            } catch (Exception e) {
                log.warn("Failed to parse feedbacks from {}: {}", host, e.getMessage());
            }
        }
        return null;
    }

    private String buildText(JsonNode fb) {
        StringBuilder sb = new StringBuilder();
        String body = text(fb.path("text"));
        String pros = text(fb.path("pros"));
        String cons = text(fb.path("cons"));
        if (!body.isBlank()) sb.append(body);
        if (!pros.isBlank()) sb.append(sb.length() > 0 ? "\n" : "").append("Достоинства: ").append(pros);
        if (!cons.isBlank()) sb.append(sb.length() > 0 ? "\n" : "").append("Недостатки: ").append(cons);
        return sb.toString();
    }

    private LocalDate parseDate(String raw) {
        if (raw == null || raw.length() < 10) return LocalDate.now();
        try {
            return LocalDate.parse(raw.substring(0, 10));
        } catch (Exception e) {
            return LocalDate.now();
        }
    }

    private String text(JsonNode node) {
        return node == null || node.isMissingNode() || node.isNull() ? "" : node.asText("").trim();
    }
}
