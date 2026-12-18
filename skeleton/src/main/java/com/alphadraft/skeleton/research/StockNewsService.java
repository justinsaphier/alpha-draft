package com.alphadraft.skeleton.research;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

// Headlines for one stock at a time, fetched only when somebody opens that stock and then kept for six
// hours. However many people open it, one request goes out. When the source fails or the budget is
// spent, the last headlines are served instead.
@Service
public class StockNewsService {

    // newsAvailable is false when no news source is set up. pending means headlines are on their way:
    // ask again in a moment. stale means these are older than usual because the source did not answer.
    public record News(boolean newsAvailable, boolean pending, boolean stale, Instant fetchedAt, List<Headline> headlines) {
    }

    static final Duration FRESH_FOR = Duration.ofHours(6);
    static final Duration RETRY_AFTER_FAILURE = Duration.ofMinutes(5);
    static final int MAX_HEADLINES = 5;
    static final int DAYS_BACK = 7;

    private static final Logger log = LoggerFactory.getLogger(StockNewsService.class);
    private static final News UNAVAILABLE = new News(false, false, false, null, List.of());
    private static final TypeReference<List<Headline>> HEADLINES = new TypeReference<>() { };

    private final HeadlineSource source;
    private final StockNewsRepository store;
    private final Clock clock;
    private final CallBudget budget;
    private final ConcurrentHashMap<String, CompletableFuture<News>> fetching = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Instant> failedAt = new ConcurrentHashMap<>();

    @Autowired
    public StockNewsService(HeadlineSource source, StockNewsRepository store, Clock clock,
                            @Value("${app.news.calls-per-minute:30}") int callsPerMinute) {
        this.source = source;
        this.store = store;
        this.clock = clock;
        this.budget = new CallBudget(callsPerMinute, clock);
    }

    // Waits at most this long for the news source; the answer is pending when it takes longer.
    public News news(String ticker, Duration patience) {
        if (!source.isConfigured()) {
            return UNAVAILABLE;
        }
        News saved = saved(ticker).orElse(null);
        if (saved != null && !saved.stale()) {
            return saved;
        }
        CompletableFuture<News> fetch = fetch(ticker);
        if (fetch != null) {
            try {
                return fetch.get(patience.toMillis(), TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                return new News(true, true, saved != null, saved == null ? null : saved.fetchedAt(), headlinesOf(saved));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException e) {
                // Already logged; fall back to what is saved.
            }
        }
        return saved != null ? saved : new News(true, false, true, null, List.of());
    }

    private static List<Headline> headlinesOf(News news) {
        return news == null ? List.of() : news.headlines();
    }

    // The fetch under way for this ticker, or a new one. Null when none may start now.
    private CompletableFuture<News> fetch(String ticker) {
        CompletableFuture<News> mine = new CompletableFuture<>();
        CompletableFuture<News> running = fetching.putIfAbsent(ticker, mine);
        if (running != null) {
            return running;
        }
        Instant failed = failedAt.get(ticker);
        if ((failed != null && clock.instant().isBefore(failed.plus(RETRY_AFTER_FAILURE))) || !budget.tryTake()) {
            fetching.remove(ticker, mine);
            mine.completeExceptionally(new IllegalStateException("Not asking the news source right now"));
            return null;
        }
        LocalDate today = LocalDate.ofInstant(clock.instant(), clock.getZone());
        CompletableFuture<List<Headline>> request;
        try {
            request = source.fetch(ticker, today.minusDays(DAYS_BACK), today);
        } catch (RuntimeException e) {
            request = CompletableFuture.failedFuture(e);
        }
        request.thenApply(headlines -> save(ticker, headlines)).whenComplete((news, error) -> {
            if (error == null) {
                failedAt.remove(ticker);
            } else {
                failed(ticker, error);
            }
            // Saved before it stops being "under way", so nobody in between starts a second fetch.
            fetching.remove(ticker, mine);
            if (error == null) {
                mine.complete(news);
            } else {
                mine.completeExceptionally(error);
            }
        });
        return mine;
    }

    private void failed(String ticker, Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        failedAt.put(ticker, clock.instant());
        if (cause instanceof HeadlineSource.RateLimitedException) {
            budget.pauseFor(Duration.ofMinutes(1));
        }
        log.warn("Could not fetch headlines for {}: {}", ticker, cause.toString());
    }

    private News save(String ticker, List<Headline> headlines) {
        List<Headline> newest = headlines.stream().limit(MAX_HEADLINES).toList();
        Instant now = clock.instant();
        try {
            store.save(new StockNews(ticker, now, JsonMapper.shared().writeValueAsString(newest)));
        } catch (RuntimeException e) {
            // Two servers may save the same ticker at once. The headlines are still good to show.
            log.warn("Could not save the headlines for {}: {}", ticker, e.getMessage());
        }
        return new News(true, false, false, now, newest);
    }

    private Optional<News> saved(String ticker) {
        return store.findById(ticker).map(row -> {
            boolean stale = !clock.instant().isBefore(row.getFetchedAt().plus(FRESH_FOR));
            return new News(true, false, stale, row.getFetchedAt(), read(row));
        });
    }

    private static List<Headline> read(StockNews row) {
        try {
            return JsonMapper.shared().readValue(row.getItemsJson(), HEADLINES);
        } catch (JacksonException e) {
            return List.of();
        }
    }
}
