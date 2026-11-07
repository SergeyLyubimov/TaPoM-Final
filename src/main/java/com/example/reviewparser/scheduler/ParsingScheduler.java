package com.example.reviewparser.scheduler;

import com.example.reviewparser.service.ReviewParsingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ParsingScheduler {

    private static final Logger log = LoggerFactory.getLogger(ParsingScheduler.class);

    private final ReviewParsingService parsingService;

    public ParsingScheduler(ReviewParsingService parsingService) {
        this.parsingService = parsingService;
    }

    @Scheduled(initialDelay = 2000, fixedDelay = 3000)
    public void processQueue() {
        if (parsingService.queueSize() > 0) {
            parsingService.drainQueueAndParse();
        }
    }
}
