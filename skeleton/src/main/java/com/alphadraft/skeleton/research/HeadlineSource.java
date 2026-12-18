package com.alphadraft.skeleton.research;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;

// Where company news comes from. Without a source there are no headlines: they are never made up,
// not even in the dev profile.
public interface HeadlineSource {

    // The source answered "too many requests", so nothing should be asked for a while.
    class RateLimitedException extends RuntimeException {
        RateLimitedException() {
            super("The news source's rate limit is reached");
        }
    }

    boolean isConfigured();

    // Newest first. Fails when the source cannot be reached or does not answer properly.
    CompletableFuture<List<Headline>> fetch(String ticker, LocalDate from, LocalDate to);

    HeadlineSource NONE = new HeadlineSource() {
        @Override
        public boolean isConfigured() {
            return false;
        }

        @Override
        public CompletableFuture<List<Headline>> fetch(String ticker, LocalDate from, LocalDate to) {
            return CompletableFuture.failedFuture(new IllegalStateException("No news source is configured"));
        }
    };
}
