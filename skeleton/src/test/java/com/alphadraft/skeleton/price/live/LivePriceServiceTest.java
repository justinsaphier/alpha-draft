package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.price.PriceRefreshFinished;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LivePriceServiceTest {

    private static Instant newYork(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(MarketSession.NEW_YORK).toInstant();
    }

    private final MutableClock clock = new MutableClock(newYork("2026-12-17T11:00"));
    private final StoredCloses stored = new StoredCloses()
            .close("AAPL", "2026-12-15", "228.0000")
            .close("AAPL", "2026-12-16", "230.5000")
            .stock("NEW");

    private LivePriceService service() {
        return new LivePriceService(new NoLiveQuoteSource(), stored.book(), new ManualScheduler(clock), clock);
    }

    @Test
    void withoutATradeTheQuoteIsTheLatestCloseMarkedNotLive() {
        LiveQuote quote = service().latest("AAPL").orElseThrow();

        assertEquals(new LiveQuote("AAPL", new BigDecimal("230.5000"), new BigDecimal("228.0000"),
                new BigDecimal("2.5000"), new BigDecimal("1.0965"), newYork("2026-12-16T16:00"), false), quote);
    }

    @Test
    void aTradeIsLiveAndMeasuredAgainstTheLatestCloseBeforeItsDay() {
        LivePriceService service = service();
        service.onTrade("AAPL", new BigDecimal("232.1"), newYork("2026-12-17T10:59:59"));

        LiveQuote quote = service.latest("AAPL").orElseThrow();

        assertTrue(quote.live());
        assertEquals(new BigDecimal("232.1000"), quote.price());
        assertEquals(new BigDecimal("230.5000"), quote.prevClose());
        assertEquals(new BigDecimal("1.6000"), quote.change());
        assertEquals(new BigDecimal("0.6941"), quote.changePct());
        assertEquals(newYork("2026-12-17T10:59:59"), quote.at());
    }

    @Test
    void anEveningTradeAfterTodaysCloseIsStoredIsMeasuredAgainstYesterday() {
        stored.close("AAPL", "2026-12-17", "233.0000");
        LivePriceService service = service();
        service.onTrade("AAPL", new BigDecimal("233.5"), newYork("2026-12-17T17:30"));

        LiveQuote quote = service.latest("AAPL").orElseThrow();

        assertTrue(quote.live());
        assertEquals(new BigDecimal("230.5000"), quote.prevClose());
        assertEquals(new BigDecimal("3.0000"), quote.change());
    }

    @Test
    void aTradeFromBeforeTheLatestStoredCloseLosesToIt() {
        LivePriceService service = service();
        service.onTrade("AAPL", new BigDecimal("229.0"), newYork("2026-12-16T10:00"));

        LiveQuote quote = service.latest("AAPL").orElseThrow();

        assertFalse(quote.live());
        assertEquals(new BigDecimal("230.5000"), quote.price());
    }

    @Test
    void pricesGetFourDecimalsRoundedHalfUpLikeStoredCloses() {
        LivePriceService service = service();
        service.onTrade("AAPL", new BigDecimal("234.12345"), newYork("2026-12-17T11:00"));
        assertEquals(new BigDecimal("234.1235"), service.latest("AAPL").orElseThrow().price());

        service.onTrade("AAPL", new BigDecimal("234.12344"), newYork("2026-12-17T11:00:01"));
        assertEquals(new BigDecimal("234.1234"), service.latest("AAPL").orElseThrow().price());
    }

    @Test
    void anOlderTradeArrivingLateIsIgnoredAndChangesAreReportedOnce() {
        LivePriceService service = service();
        service.onTrade("AAPL", new BigDecimal("232"), newYork("2026-12-17T11:00:02"));
        service.onTrade("AAPL", new BigDecimal("231"), newYork("2026-12-17T11:00:01"));

        assertEquals(new BigDecimal("232.0000"), service.latest("AAPL").orElseThrow().price());
        assertEquals(Set.of("AAPL"), service.drainChanged());
        assertEquals(Set.of(), service.drainChanged());

        // The very same trade again is not a change.
        service.onTrade("AAPL", new BigDecimal("232.0000"), newYork("2026-12-17T11:00:02"));
        assertEquals(Set.of(), service.drainChanged());
    }

    @Test
    void aStockWithNoCloseHasNoQuoteUntilItTradesAndThenNoChange() {
        LivePriceService service = service();
        assertTrue(service.latest("NEW").isEmpty());

        service.onTrade("NEW", new BigDecimal("10"), newYork("2026-12-17T11:00"));
        LiveQuote quote = service.latest("NEW").orElseThrow();

        assertTrue(quote.live());
        assertNull(quote.prevClose());
        assertNull(quote.change());
        assertNull(quote.changePct());
    }

    @Test
    void incompleteOrNonPositiveTradesAreIgnored() {
        LivePriceService service = service();
        service.onTrade("AAPL", BigDecimal.ZERO, newYork("2026-12-17T11:00"));
        service.onTrade("AAPL", new BigDecimal("-1"), newYork("2026-12-17T11:00"));
        service.onTrade(null, BigDecimal.TEN, newYork("2026-12-17T11:00"));
        service.onTrade("AAPL", null, newYork("2026-12-17T11:00"));
        service.onTrade("AAPL", BigDecimal.TEN, null);

        assertFalse(service.latest("AAPL").orElseThrow().live());
        assertEquals(Set.of(), service.drainChanged());
    }

    @Test
    void forgettingATickerFallsBackToTheStoredClose() {
        LivePriceService service = service();
        service.onTrade("AAPL", new BigDecimal("232"), newYork("2026-12-17T11:00"));

        service.forget(List.of("AAPL"));

        assertFalse(service.latest("AAPL").orElseThrow().live());
        assertEquals(Set.of(), service.drainChanged());
    }

    @Test
    void latestOfManyKeepsTheOrderAskedAndSkipsTickersWithNoPrice() {
        LivePriceService service = service();
        service.onTrade("NEW", new BigDecimal("10"), newYork("2026-12-17T11:00"));

        assertEquals(List.of("NEW", "AAPL"), List.copyOf(service.latest(List.of("NEW", "ZZZZ", "AAPL")).keySet()));
    }

    @Test
    void theSnapshotCarriesSessionSourceAndUnknownTickers() {
        LiveSnapshot snapshot = service().snapshot(List.of("AAPL"), List.of("ZZZZ"));

        assertEquals(clock.instant(), snapshot.asOf());
        assertEquals(MarketSession.REGULAR, snapshot.session());
        assertEquals("none", snapshot.source());
        assertFalse(snapshot.connected());
        assertEquals(List.of("AAPL"), snapshot.quotes().stream().map(LiveQuote::ticker).toList());
        assertEquals(List.of("ZZZZ"), snapshot.unknown());
    }

    @Test
    void theCloseBookMeasuresTradesAgainstTheLatestCloseBeforeTheirDay() {
        LiveCloseBook.Closes closes = new LiveCloseBook.Closes(new BigDecimal("230.5"), LocalDate.parse("2026-12-16"),
                new BigDecimal("228"), LocalDate.parse("2026-12-15"));

        assertEquals(new BigDecimal("230.5"), closes.before(LocalDate.parse("2026-12-17")));
        assertEquals(new BigDecimal("230.5"), closes.before(LocalDate.parse("2026-12-21"))); // after a weekend
        assertEquals(new BigDecimal("228"), closes.before(LocalDate.parse("2026-12-16")));
        assertNull(closes.before(LocalDate.parse("2026-12-15")));
        assertNull(new LiveCloseBook.Closes(BigDecimal.ONE, LocalDate.parse("2026-12-16"), null, null)
                .before(LocalDate.parse("2026-12-16")));
    }

    @Test
    void theCloseBookKnowsThePoolAndKeepsOldDataWhenALoadFails() {
        LiveCloseBook book = stored.book();
        assertTrue(book.isInPool("AAPL"));
        assertTrue(book.isInPool("NEW"));
        assertFalse(book.isInPool("ZZZZ"));
        assertTrue(book.closes("NEW").isEmpty());

        stored.failing = true;
        book.reload();
        assertEquals(new BigDecimal("230.5000"), book.latestClose("AAPL").orElseThrow());

        // A finished price refresh reloads straight away.
        stored.failing = false;
        stored.close("AAPL", "2026-12-17", "233.0000");
        book.onPricesRefreshed(new PriceRefreshFinished(1));
        assertEquals(new BigDecimal("233.0000"), book.latestClose("AAPL").orElseThrow());
        assertEquals(new BigDecimal("230.5000"), book.closes("AAPL").orElseThrow().previous());
    }
}
