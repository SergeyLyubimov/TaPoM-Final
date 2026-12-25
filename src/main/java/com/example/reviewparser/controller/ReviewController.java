package com.example.reviewparser.controller;

import com.example.reviewparser.dto.ParseRequest;
import com.example.reviewparser.dto.ParseResponse;
import com.example.reviewparser.service.ReviewParsingService;
import com.example.reviewparser.service.ReviewQueryService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class ReviewController {

    private final ReviewParsingService parsingService;
    private final ReviewQueryService queryService;

    public ReviewController(ReviewParsingService parsingService, ReviewQueryService queryService) {
        this.parsingService = parsingService;
        this.queryService = queryService;
    }

    @PostMapping("/parse")
    public ResponseEntity<ParseResponse> parse(@Valid @RequestBody ParseRequest request) {
        int accepted = parsingService.submit(request.getUrls());
        return ResponseEntity.accepted().body(new ParseResponse(
                "URLs accepted and queued for parsing. Query /answer in a few seconds.",
                request.getUrls(), accepted));
    }

    @GetMapping("/answer")
    public ResponseEntity<Map<String, Object>> answer(
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String direction,
            @RequestParam(required = false) Integer minRating,
            @RequestParam(required = false) String source,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 1000) {
            return ResponseEntity.badRequest().body(Map.of("error", "Expected page >= 0 and size from 1 to 1000"));
        }
        return ResponseEntity.ok(queryService.query(sortBy, direction, minRating, source, page, size));
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        return ResponseEntity.ok(parsingService.stats());
    }
}
