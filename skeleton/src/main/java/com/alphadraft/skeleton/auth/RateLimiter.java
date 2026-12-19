package com.alphadraft.skeleton.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

// Allows each key (an email, an IP address) a number of tries in any stretch of time. Kept in memory:
// the app runs as one server, and forgetting the counts on a restart does no harm.
public class RateLimiter {

    // Past this many keys the one longest without a try is forgotten, so a flood of made-up keys cannot
    // fill the memory.
    static final int MAX_KEYS = 10_000;

    private final int limit;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> tries = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Deque<Instant>> eldest) {
            return size() > MAX_KEYS;
        }
    };

    public RateLimiter(int limit, Duration window, Clock clock) {
        this.limit = limit;
        this.window = window;
        this.clock = clock;
    }

    // Counts this try and returns true, or returns false (and counts nothing) when the key has none left.
    public synchronized boolean tryAcquire(String key) {
        Instant now = clock.instant();
        Deque<Instant> recent = tries.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!recent.isEmpty() && !recent.peekFirst().isAfter(now.minus(window))) {
            recent.removeFirst();
        }
        if (recent.size() >= limit) {
            return false;
        }
        recent.addLast(now);
        return true;
    }
}
