package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

// The dev profile's made-up prices: repeatable with a seed, near the stored closes, every 250-1000 ms.
class SimulatedLiveQuoteSourceTest {

    private record Tick(String ticker, BigDecimal price, Instant at) {
    }

    private static final Map<String, BigDecimal> CLOSES = Map.of("AAPL", new BigDecimal("230.5000"));

    private static List<BigDecimal> walk(long seed, String ticker, int steps) {
        SimulatedLiveQuoteSource.Walk walk = new SimulatedLiveQuoteSource.Walk(ticker, seed, new BigDecimal("230.50"));
        List<BigDecimal> prices = new ArrayList<>();
        for (int i = 0; i < steps; i++) {
            prices.add(walk.next());
            walk.gapMillis();
        }
        return prices;
    }

    @Test
    void theSameSeedRepeatsTheSamePricesAndAnotherSeedDoesNot() {
        assertEquals(walk(42, "AAPL", 200), walk(42, "AAPL", 200));
        assertNotEquals(walk(42, "AAPL", 200), walk(43, "AAPL", 200));
        // Each ticker has its own sequence.
        assertNotEquals(walk(42, "AAPL", 200), walk(42, "MSFT", 200));
    }

    @Test
    void pricesStayNearTheAnchorInCents() {
        SimulatedLiveQuoteSource.Walk walk = new SimulatedLiveQuoteSource.Walk("AAPL", 7, new BigDecimal("230.50"));
        for (int i = 0; i < 20_000; i++) {
            BigDecimal price = walk.next();
            assertEquals(2, price.scale());
            double drift = Math.abs(price.doubleValue() / 230.50 - 1);
            assertTrue(drift < 0.05, "step " + i + " drifted to " + price);
        }
    }

    @Test
    void gapsAreBetweenAQuarterSecondAndASecond() {
        SimulatedLiveQuoteSource.Walk walk = new SimulatedLiveQuoteSource.Walk("AAPL", 7, BigDecimal.TEN);
        for (int i = 0; i < 1000; i++) {
            long gap = walk.gapMillis();
            assertTrue(gap >= 250 && gap < 1000, "gap " + gap);
        }
    }

    private static List<Tick> run(long seed, List<String> tickers, Duration duration) {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-17T08:00:00Z")); // 3 AM in New York
        ManualScheduler scheduler = new ManualScheduler(clock);
        SimulatedLiveQuoteSource source = new SimulatedLiveQuoteSource(
                t -> Optional.ofNullable(CLOSES.get(t)), scheduler, null, clock, seed, 50);
        List<Tick> ticks = new ArrayList<>();
        source.start((ticker, price, at) -> ticks.add(new Tick(ticker, price, at)));
        source.subscribe(tickers);
        scheduler.advance(duration);
        return ticks;
    }

    @Test
    void watchedTickersTradeRightAwayAndThenEveryQuarterToOneSecondAtAnyHour() {
        List<Tick> ticks = run(1, List.of("AAPL"), Duration.ofSeconds(10));

        assertEquals(Instant.parse("2026-12-17T08:00:00Z"), ticks.get(0).at());
        assertTrue(ticks.size() >= 10 && ticks.size() <= 41, ticks.size() + " ticks in 10 s");
        for (int i = 1; i < ticks.size(); i++) {
            long gap = Duration.between(ticks.get(i - 1).at(), ticks.get(i).at()).toMillis();
            // The loop runs every 50 ms, so a trade can come up to one loop late.
            assertTrue(gap >= 250 && gap <= 1050, "gap " + gap);
        }
        assertTrue(ticks.stream().allMatch(t -> Math.abs(t.price().doubleValue() / 230.5 - 1) < 0.02));
    }

    @Test
    void aStockWithNoStoredCloseGetsAMadeUpLevel() {
        List<Tick> ticks = run(1, List.of("NEW"), Duration.ofSeconds(1));

        double level = 50 + Math.floorMod("NEW".hashCode(), 400);
        assertFalse(ticks.isEmpty());
        assertTrue(ticks.stream().allMatch(t -> t.ticker().equals("NEW") && Math.abs(t.price().doubleValue() / level - 1) < 0.02));
    }

    @Test
    void aWholeRunRepeatsWithTheSameSeed() {
        assertEquals(run(99, List.of("AAPL", "NEW"), Duration.ofSeconds(5)),
                run(99, List.of("AAPL", "NEW"), Duration.ofSeconds(5)));
    }

    @Test
    void onlyWatchedTickersTradeAndClosingStopsIt() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-17T08:00:00Z"));
        ManualScheduler scheduler = new ManualScheduler(clock);
        SimulatedLiveQuoteSource source = new SimulatedLiveQuoteSource(
                t -> Optional.ofNullable(CLOSES.get(t)), scheduler, null, clock, 5, 50);
        List<Tick> ticks = new ArrayList<>();
        assertFalse(source.isConnected());
        source.start((ticker, price, at) -> ticks.add(new Tick(ticker, price, at)));
        scheduler.runDue();
        assertTrue(source.isConnected());
        assertEquals("simulated", source.name());

        source.subscribe(List.of("AAPL", "MSFT"));
        scheduler.advance(Duration.ofSeconds(2));
        source.subscribe(List.of("MSFT"));
        int before = (int) ticks.stream().filter(t -> t.ticker().equals("AAPL")).count();
        scheduler.advance(Duration.ofSeconds(3));
        assertEquals(before, ticks.stream().filter(t -> t.ticker().equals("AAPL")).count());

        source.close();
        scheduler.runDue();
        int total = ticks.size();
        scheduler.advance(Duration.ofSeconds(3));
        assertEquals(total, ticks.size());
        assertFalse(source.isConnected());
    }
}
