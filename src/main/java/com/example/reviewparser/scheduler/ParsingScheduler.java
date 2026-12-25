package com.example.reviewparser.scheduler;

import com.example.reviewparser.service.ReviewParsingService;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ParsingScheduler {

    private final ReviewParsingService parsingService;

    public ParsingScheduler(ReviewParsingService parsingService) {
        this.parsingService = parsingService;
    }

    @Scheduled(fixedDelayString = "${app.queue.delay-ms:100}")
    public void processQueue() {
        if (parsingService.queueSize() > 0) {
            parsingService.drainQueueAndParse();
        }
    }
}

