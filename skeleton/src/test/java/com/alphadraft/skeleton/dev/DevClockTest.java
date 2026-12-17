package com.alphadraft.skeleton.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

class DevClockTest {

    private static final Instant NOW = Instant.parse("2026-12-17T22:00:00Z");

    private final DevClock clock = new DevClock(Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void replayShowsThePastOnlyOnTheSeedersThread() throws Exception {
        Instant past = Instant.parse("2026-06-01T14:00:00Z");
        clock.replayAt(past);

        assertEquals(past, clock.instant());
        assertTrue(clock.isReplaying());
        assertEquals(NOW, CompletableFuture.supplyAsync(clock::instant).get());

        clock.advance(Duration.ofMinutes(5));
        assertEquals(past.plusSeconds(300), clock.instant());
        assertEquals(LocalDate.of(2026, 6, 1), LocalDate.now(clock.withZone(ZoneId.of("America/New_York"))));

        clock.backToRealTime();
        assertEquals(NOW, clock.instant());
        assertFalse(clock.isReplaying());
    }

    @Test
    void replayNeverRunsAheadOfTheRealTime() {
        clock.replayAt(NOW.plusSeconds(3600));
        assertEquals(NOW, clock.instant());
        clock.backToRealTime();
    }
}
