package com.example.reviewparser.source;

import com.example.reviewparser.model.Review;
import com.example.reviewparser.service.PageFetcher;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Component
@Order(20)
public class GenericHtmlReviewSource implements ReviewSource {

    private static final Logger log = LoggerFactory.getLogger(GenericHtmlReviewSource.class);

    private static final String[] REVIEW_BLOCK_SELECTORS = {
            "[itemprop=review]", "[data-review-id]", ".review",
            ".review-item", ".comment", ".product-review", ".response"
    };

    private final PageFetcher fetcher;

    public GenericHtmlReviewSource(PageFetcher fetcher) {
        this.fetcher = fetcher;
    }

    @Override
    public boolean supports(String url) {
        return url != null && url.startsWith("http");
    }

    @Override
    public String type() {
        return "HTML";
    }

    @Override
    public List<Review> parse(String url) {
        List<Review> result = new ArrayList<>();
        String html = fetcher.fetchHtml(url);
        if (html == null || html.isBlank()) return result;

        try {
            Document doc = Jsoup.parse(html, url);
            Elements blocks = new Elements();
            for (String selector : REVIEW_BLOCK_SELECTORS) {
                blocks = doc.select(selector);
                if (!blocks.isEmpty()) break;
            }

            String sourceType = detectType(url);
            for (Element block : blocks) {
                String author = firstText(block,
                        "[itemprop=author]", ".author", ".user-name", ".review-author");
                String text = firstText(block,
                        "[itemprop=reviewBody]", ".review-text", ".comment-text", ".review-body", "p");
                Integer rating = extractRating(block);
                if (text != null && !text.isBlank()) {
                    result.add(new Review(
                            author != null ? author : "anonymous",
                            text.length() > 3990 ? text.substring(0, 3990) : text,
                            rating, LocalDate.now(), url, sourceType, LocalDateTime.now()));
                }
            }

            if (result.isEmpty()) {
                log.info("No server-rendered reviews at {} (likely JS-rendered / bot-protected).", url);
            } else {
                log.info("Generic HTML: parsed {} review(s) from {}", result.size(), url);
            }
        } catch (Exception e) {
            log.warn("Generic HTML extraction failed for {}: {}", url, e.getMessage());
        }
        return result;
    }

    private String firstText(Element block, String... selectors) {
        for (String s : selectors) {
            Element el = block.selectFirst(s);
            if (el != null && !el.text().isBlank()) return el.text();
        }
        return null;
    }

    private Integer extractRating(Element block) {
        Element rated = block.selectFirst("[itemprop=ratingValue], [data-rating], .rating");
        if (rated != null) {
            String raw = rated.hasAttr("data-rating") ? rated.attr("data-rating")
                    : (rated.hasAttr("content") ? rated.attr("content") : rated.text());
            try {
                return (int) Math.round(Double.parseDouble(raw.trim().replace(',', '.')));
            } catch (Exception ignored) {
                int stars = block.select(".star-filled, .star.active, .on").size();
                return stars > 0 ? stars : null;
            }
        }
        return null;
    }

    private String detectType(String url) {
        String u = url.toLowerCase();
        if (u.contains("ozon")) return "OZON";
        if (u.contains("aliexpress")) return "ALIEXPRESS";
        if (u.contains("otzovik")) return "OTZOVIK";
        return "HTML";
    }
}
