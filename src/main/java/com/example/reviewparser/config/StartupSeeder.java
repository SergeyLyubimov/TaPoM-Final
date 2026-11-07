package com.example.reviewparser.config;

import com.example.reviewparser.service.ReviewParsingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class StartupSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(StartupSeeder.class);

    private final ReviewParsingService parsingService;
    private final boolean enabled;

    public StartupSeeder(ReviewParsingService parsingService,
                         @Value("${app.seed.enabled:true}") boolean enabled) {
        this.parsingService = parsingService;
        this.enabled = enabled;
    }

    @Override
    public void run(String... args) {
        if (!enabled) {
            log.info("Startup seeding disabled. POST /parse to add URLs.");
            return;
        }
        List<String> seeds = List.of(
                "https://www.wildberries.ru/catalog/211119052/detail.aspx",
                "https://www.wildberries.ru/catalog/10033931/detail.aspx"
        );
        parsingService.submit(seeds);
        log.info("Seeded {} real Wildberries URL(s) — the scheduler will parse them shortly.",
                seeds.size());
    }
}
