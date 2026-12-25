package com.example.reviewparser;

import com.example.reviewparser.service.PageFetcher;
import com.example.reviewparser.source.WildberriesReviewSource;
import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WildberriesReviewSourceTests {
    @Test
    void reusesShardAndRefreshesStaleEntry() {
        PageFetcher fetcher = mock(PageFetcher.class);
        var source = new WildberriesReviewSource(fetcher, ObservationRegistry.create(), 1);
        String url = "https://www.wildberries.ru/catalog/211119052/detail.aspx";
        String card = "/vol2111/part211119/211119052/info/ru/card.json";
        String first = "https://basket-01.wbbasket.ru" + card;
        String second = "https://basket-02.wbbasket.ru" + card;
        when(fetcher.fetchBody(anyString(), eq(false))).thenReturn("");
        when(fetcher.fetchBody(first, false)).thenReturn("{\"imt_id\":12}");
        when(fetcher.fetchBody(matches("https://feedbacks[12]\\.wb\\.ru/feedbacks/v1/12"))).thenReturn("""
                {"feedbackCount":2,"feedbacks":[{"userName":"Ivan","productValuation":5,
                "text":"OK","createdDate":"2025-02-01"},{"text":"Second"}]}
                """);
        var reviews = source.parse(url);
        assertEquals(1, reviews.size());
        assertEquals("Ivan", reviews.get(0).getAuthor());
        assertEquals(5, reviews.get(0).getRating());
        assertEquals("2025-02-01", reviews.get(0).getReviewDate().toString());
        clearInvocations(fetcher);
        assertEquals(1, source.parse(url).size());
        verify(fetcher, times(1)).fetchBody(anyString(), eq(false));
        when(fetcher.fetchBody(first, false)).thenReturn("");
        when(fetcher.fetchBody(second, false)).thenReturn("{\"imt_id\":12}");
        assertEquals(1, source.parse(url).size());
        clearInvocations(fetcher);
        assertEquals(1, source.parse(url).size());
        verify(fetcher).fetchBody(second, false);
        verify(fetcher, times(1)).fetchBody(anyString(), eq(false));
    }
}
