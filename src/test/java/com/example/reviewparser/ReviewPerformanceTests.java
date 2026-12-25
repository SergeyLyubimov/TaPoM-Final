package com.example.reviewparser;

import com.example.reviewparser.model.Review;
import com.example.reviewparser.repository.ReviewRepository;
import com.example.reviewparser.service.ReviewQueryService;
import com.example.reviewparser.service.ReviewStorage;
import com.example.reviewparser.source.GenericHtmlReviewSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "app.seed.enabled=false")
class ReviewPerformanceTests {

    @Autowired jakarta.persistence.EntityManagerFactory factory;
    @Autowired ReviewStorage storage;
    @Autowired ReviewRepository repository;
    @Autowired ReviewQueryService queries;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        repository.deleteAllInBatch();
    }

    @Test
    void filtersBeforePagination() {
        String html = "<div class='review'><p>OK</p><i data-rating='5'></i></div>";
        storage.save(GenericHtmlReviewSource.parseHtml(html.repeat(3), "http://example.test"));
        storage.save(GenericHtmlReviewSource.parseHtml(html, "https://ozon.ru/item"));
        var result = queries.query("rating", "desc", 4, "html", 1, 2);
        assertEquals(3L, result.get("totalElements"));
        assertEquals(2, result.get("totalPages"));
        assertEquals(1, ((List<?>) result.get("content")).size());
        assertEquals(0L, queries.query("id", "asc", 6, null, 0, 20).get("totalElements"));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from information_schema.indexes
                where index_name = 'IDX_SOURCE_RATING'
                """, Integer.class));
    }

    @Test
    void fullPageRequiresOnlySelectAndCount() {
        String html = "<div class='review'><p>OK</p><i data-rating='5'></i></div>";
        storage.save(GenericHtmlReviewSource.parseHtml(html.repeat(100), "http://example.test"));
        var stats = factory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        boolean enabled = stats.isStatisticsEnabled();
        stats.setStatisticsEnabled(true);
        try {
            for (int size : List.of(1, 20, 50)) {
                long before = stats.getPrepareStatementCount();
                var result = queries.query("rating", "desc", 4, "html", 0, size);
                assertEquals(100L, result.get("totalElements"));
                assertEquals(2, stats.getPrepareStatementCount() - before);
            }
        } finally {
            stats.setStatisticsEnabled(enabled);
        }
        String plan = jdbc.queryForObject("""
                explain analyze select * from reviews where source_type = 'HTML' and rating >= 4
                order by rating desc, id fetch first 20 rows only
                """, String.class);
        System.out.println(plan);
        assertTrue(plan.contains("IDX_SOURCE_RATING"));
    }

    @Test
    void failedBatchRollsBack() {
        Review invalid = new Review();
        invalid.setAuthor("x".repeat(256));
        assertThrows(DataAccessException.class, () -> storage.save(List.of(new Review(), invalid)));
        assertEquals(0, repository.count());
    }
}
