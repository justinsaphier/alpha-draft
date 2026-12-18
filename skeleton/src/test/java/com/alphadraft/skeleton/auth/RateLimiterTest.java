package com.alphadraft.skeleton.auth;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    private Instant now = Instant.parse("2026-12-18T12:00:00Z");
    private final Clock clock = new Clock() {
        @Override
        public Instant instant() {
            return now;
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

    @Test
    void eachKeyGetsItsOwnTriesAndTheyComeBackOneByOne() {
        RateLimiter limiter = new RateLimiter(2, Duration.ofHours(1), clock);
        assertTrue(limiter.tryAcquire("a"));
        now = now.plus(Duration.ofMinutes(30));
        assertTrue(limiter.tryAcquire("a"));
        assertFalse(limiter.tryAcquire("a"));
        assertTrue(limiter.tryAcquire("b"));

        now = now.plus(Duration.ofMinutes(30));
        assertTrue(limiter.tryAcquire("a"), "the first try is an hour old");
        assertFalse(limiter.tryAcquire("a"), "the second is not, and refused tries were not counted");
    }
}
