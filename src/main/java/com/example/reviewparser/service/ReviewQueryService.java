package com.example.reviewparser.service;

import com.example.reviewparser.model.Review;
import com.example.reviewparser.repository.ReviewRepository;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ReviewQueryService {

    private final ReviewRepository repository;

    public ReviewQueryService(ReviewRepository repository) {
        this.repository = repository;
    }

    public Map<String, Object> query(String sortBy, String direction,
                                     Integer minRating, String source,
                                     int page, int size) {

        List<Review> all = repository.findAll();

        Comparator<Review> comparator = buildComparator(sortBy);
        if ("desc".equalsIgnoreCase(direction)) {
            comparator = comparator.reversed();
        }

        List<Review> filteredSorted = all.parallelStream()
                .filter(r -> minRating == null || (r.getRating() != null && r.getRating() >= minRating))
                .filter(r -> source == null || source.isBlank()
                        || source.equalsIgnoreCase(r.getSourceType()))
                .sorted(comparator)
                .collect(Collectors.toList());

        int total = filteredSorted.size();
        int from = Math.max(0, page * size);
        int to = Math.min(total, from + size);
        List<Review> content = from >= total ? List.of() : filteredSorted.subList(from, to);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("totalElements", total);
        response.put("page", page);
        response.put("size", size);
        response.put("totalPages", (int) Math.ceil((double) total / size));
        response.put("sortBy", sortBy);
        response.put("direction", direction);
        response.put("content", content);
        return response;
    }

    private Comparator<Review> buildComparator(String sortBy) {
        if (sortBy == null) {
            return Comparator.comparing(Review::getId, Comparator.nullsLast(Comparator.naturalOrder()));
        }
        switch (sortBy.toLowerCase()) {
            case "rating":
                return Comparator.comparing(Review::getRating, Comparator.nullsLast(Comparator.naturalOrder()));
            case "date":
                return Comparator.comparing(Review::getReviewDate, Comparator.nullsLast(Comparator.naturalOrder()));
            case "author":
                return Comparator.comparing(Review::getAuthor, Comparator.nullsLast(Comparator.naturalOrder()));
            case "source":
                return Comparator.comparing(Review::getSourceType, Comparator.nullsLast(Comparator.naturalOrder()));
            default:
                return Comparator.comparing(Review::getId, Comparator.nullsLast(Comparator.naturalOrder()));
        }
    }
}
