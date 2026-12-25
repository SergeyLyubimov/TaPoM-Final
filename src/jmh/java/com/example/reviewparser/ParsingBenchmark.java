package com.example.reviewparser;

import com.example.reviewparser.source.GenericHtmlReviewSource;
import org.openjdk.jmh.annotations.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class ParsingBenchmark {

    @Param({"8", "80"})
    public int pages;
    private List<String> html;

    @Setup
    public void setup() {
        html = new ArrayList<>();
        for (int i = 0; i < pages; i++) {
            html.add(("<div class='review'><b class='author'>User " + i
                    + "</b><p>Text</p><i data-rating='5'></i></div>").repeat(100));
        }
        if (loop() != pages * 100 || stream() != loop() || parallelStream() != loop()) {
            throw new IllegalStateException("Unexpected review count");
        }
    }

    private int parse(String page) {
        return GenericHtmlReviewSource.parseHtml(page, "http://localhost/reviews").size();
    }

    @Benchmark
    public int loop() {
        int count = 0;
        for (String page : html) count += parse(page);
        return count;
    }

    @Benchmark
    public int stream() {
        return html.stream().mapToInt(this::parse).sum();
    }

    @Benchmark
    public int parallelStream() {
        return html.parallelStream().mapToInt(this::parse).sum();
    }
}
