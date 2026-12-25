package com.example.reviewparser.service;

import com.example.reviewparser.model.Review;
import com.example.reviewparser.repository.ReviewRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Service
public class ReviewQueryService {

    private final ReviewRepository repository;

    public ReviewQueryService(ReviewRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> query(String sortBy, String direction,
                                     Integer minRating, String source,
                                     int page, int size) {
        Specification<Review> filter = (root, query, cb) -> cb.conjunction();
        if (minRating != null) {
            filter = filter.and((root, query, cb) -> cb.ge(root.get("rating"), minRating));
        }
        if (source != null && !source.isBlank()) {
            String type = source.toUpperCase(Locale.ROOT);
            filter = filter.and((root, query, cb) -> cb.equal(root.get("sourceType"), type));
        }

        String field = switch (sortBy.toLowerCase(Locale.ROOT)) {
            case "rating", "author" -> sortBy.toLowerCase(Locale.ROOT);
            case "date" -> "reviewDate";
            case "source" -> "sourceType";
            default -> "id";
        };
        Sort sort = Sort.by("desc".equalsIgnoreCase(direction) ? Sort.Direction.DESC : Sort.Direction.ASC, field);
        if (!field.equals("id")) {
            sort = sort.and(Sort.by("id"));
        }
        Page<Review> result = repository.findAll(filter, PageRequest.of(page, size, sort));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("totalElements", result.getTotalElements());
        response.put("page", page);
        response.put("size", size);
        response.put("totalPages", result.getTotalPages());
        response.put("sortBy", sortBy);
        response.put("direction", direction);
        response.put("content", result.getContent());
        return response;
    }
}
