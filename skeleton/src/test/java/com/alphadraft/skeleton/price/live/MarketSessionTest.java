package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class MarketSessionTest {

    // A New York wall-clock time as an instant (handles daylight saving).
    private static Instant newYork(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(MarketSession.NEW_YORK).toInstant();
    }

    @Test
    void regularHoursAreNineThirtyToFourOnWeekdays() {
        assertEquals(MarketSession.REGULAR, MarketSession.at(newYork("2026-12-17T09:30")));
        assertEquals(MarketSession.REGULAR, MarketSession.at(newYork("2026-12-17T15:59")));
        assertEquals(MarketSession.POST, MarketSession.at(newYork("2026-12-17T16:00")));
    }

    @Test
    void preMarketAfterHoursAndClosed() {
        assertEquals(MarketSession.CLOSED, MarketSession.at(newYork("2026-12-17T03:59")));
        assertEquals(MarketSession.PRE, MarketSession.at(newYork("2026-12-17T04:00")));
        assertEquals(MarketSession.PRE, MarketSession.at(newYork("2026-12-17T09:29")));
        assertEquals(MarketSession.POST, MarketSession.at(newYork("2026-12-17T19:59")));
        assertEquals(MarketSession.CLOSED, MarketSession.at(newYork("2026-12-17T20:00")));
    }

    @Test
    void weekendsAreClosedAllDay() {
        assertEquals(MarketSession.CLOSED, MarketSession.at(newYork("2026-12-19T12:00")));
        assertEquals(MarketSession.CLOSED, MarketSession.at(newYork("2026-12-20T10:00")));
    }

    @Test
    void usesNewYorkTimeAcrossDaylightSaving() {
        // 13:30 UTC is 9:30 in New York in July (UTC-4) but 8:30 in December (UTC-5).
        assertEquals(MarketSession.REGULAR, MarketSession.at(Instant.parse("2026-07-15T13:30:00Z")));
        assertEquals(MarketSession.PRE, MarketSession.at(Instant.parse("2026-12-15T13:30:00Z")));
    }
}
