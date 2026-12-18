package com.alphadraft.skeleton.research;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StockNewsServiceTest {

    private static final Duration A_MOMENT = Duration.ofMillis(20);

    private Instant time = Instant.parse("2026-12-18T15:00:00Z");
    private final Clock clock = new Clock() {
        @Override
        public Instant instant() {
            return time;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    };

    // Each fetch waits here until the test answers it.
    private final List<CompletableFuture<List<Headline>>> fetches = new ArrayList<>();
    private final HeadlineSource source = new HeadlineSource() {
        @Override
        public boolean isConfigured() {
            return true;
        }

        @Override
        public CompletableFuture<List<Headline>> fetch(String ticker, LocalDate from, LocalDate to) {
            CompletableFuture<List<Headline>> fetch = new CompletableFuture<>();
            fetches.add(fetch);
            return fetch;
        }
    };
    private final Map<String, StockNews> rows = new HashMap<>();
    private final StockNewsRepository store = mock(StockNewsRepository.class);
    private StockNewsService news;

    @BeforeEach
    void setUp() {
        when(store.findById(anyString())).thenAnswer(call -> Optional.ofNullable(rows.get(call.<String>getArgument(0))));
        when(store.save(any())).thenAnswer(call -> {
            StockNews row = call.getArgument(0);
            rows.put(row.getTicker(), row);
            return row;
        });
        news = new StockNewsService(source, store, clock, 3);
    }

    private List<Headline> stories(int count) {
        List<Headline> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            out.add(new Headline("Story " + i, "Wire", "https://example.com/" + i, time.minusSeconds(i)));
        }
        return out;
    }

    @Test
    void withoutASourceThereIsNoNewsAndNothingIsAsked() {
        StockNewsRepository untouched = mock(StockNewsRepository.class);
        StockNewsService.News none = new StockNewsService(HeadlineSource.NONE, untouched, clock, 30).news("AAPL", A_MOMENT);
        assertFalse(none.newsAvailable());
        assertTrue(none.headlines().isEmpty());
        verifyNoInteractions(untouched);
    }

    @Test
    void oneFetchServesEveryoneWhoOpensTheStockMeanwhile() {
        assertTrue(news.news("AAPL", A_MOMENT).pending());
        assertTrue(news.news("AAPL", A_MOMENT).pending());
        assertEquals(1, fetches.size());

        fetches.get(0).complete(stories(9));
        StockNewsService.News ready = news.news("AAPL", A_MOMENT);
        assertFalse(ready.pending());
        assertEquals(5, ready.headlines().size());
        assertEquals("Story 0", ready.headlines().get(0).title());
        assertEquals(time, ready.headlines().get(0).at());
    }

    @Test
    void keepsHeadlinesForSixHoursThenServesThemStaleWhenTheSourceFails() {
        news.news("AAPL", A_MOMENT);
        fetches.get(0).complete(stories(2));
        time = time.plus(Duration.ofHours(5));
        assertFalse(news.news("AAPL", A_MOMENT).stale());
        assertEquals(1, fetches.size());

        time = time.plus(Duration.ofHours(2));
        news.news("AAPL", A_MOMENT);
        assertEquals(2, fetches.size());
        fetches.get(1).completeExceptionally(new IllegalStateException("down"));
        StockNewsService.News stale = news.news("AAPL", A_MOMENT);
        assertTrue(stale.stale());
        assertFalse(stale.pending());
        assertEquals(2, stale.headlines().size());
        assertEquals(2, fetches.size(), "a failure is not retried at once");

        time = time.plus(StockNewsService.RETRY_AFTER_FAILURE);
        news.news("AAPL", A_MOMENT);
        assertEquals(3, fetches.size());
    }

    @Test
    void staysWithinItsCallsPerMinute() {
        for (String ticker : List.of("A", "B", "C", "D")) {
            news.news(ticker, A_MOMENT);
        }
        assertEquals(3, fetches.size());
        assertTrue(news.news("D", A_MOMENT).newsAvailable());
        time = time.plusSeconds(20);
        news.news("D", A_MOMENT);
        assertEquals(4, fetches.size());
    }

    @Test
    void aRateLimitAnswerPausesEveryStock() {
        news.news("A", A_MOMENT);
        fetches.get(0).completeExceptionally(new HeadlineSource.RateLimitedException());
        time = time.plusSeconds(30);
        news.news("B", A_MOMENT);
        assertEquals(1, fetches.size());
        time = time.plusSeconds(31);
        news.news("B", A_MOMENT);
        assertEquals(2, fetches.size());
    }
}
