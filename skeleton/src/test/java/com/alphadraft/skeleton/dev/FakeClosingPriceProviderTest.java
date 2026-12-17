package com.alphadraft.skeleton.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.price.ClosingPrice;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FakeClosingPriceProviderTest {

    private static FakeClosingPriceProvider at(String instant) {
        return new FakeClosingPriceProvider(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC));
    }

    @Test
    void aStockHasTheSameCloseOnADayWhicheverWayItIsAskedFor() {
        FakeClosingPriceProvider prices = at("2026-12-17T22:00:00Z");
        LocalDate day = LocalDate.of(2026, 11, 20);

        BigDecimal once = prices.close("AAPL", day);
        Map<LocalDate, BigDecimal> walk = prices.closes("AAPL", LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 30));

        assertEquals(once, walk.get(day));
        assertEquals(once, at("2027-05-01T12:00:00Z").close("AAPL", day));
        assertNotEquals(once, prices.close("MSFT", day));
        assertEquals(2, once.scale());
    }

    @Test
    void theLatestCloseIsTheLastSessionThatHasFinished() {
        // Thursday 17 December 2026: 3:59 PM and 4:00 PM in New York.
        ClosingPrice beforeTheClose = at("2026-12-17T20:59:00Z").latestClose("KO").orElseThrow();
        ClosingPrice afterTheClose = at("2026-12-17T21:00:00Z").latestClose("KO").orElseThrow();
        // Sunday 20 December: Friday's close.
        ClosingPrice weekend = at("2026-12-20T15:00:00Z").latestClose("KO").orElseThrow();

        assertEquals(LocalDate.of(2026, 12, 16), beforeTheClose.tradeDate());
        assertEquals(LocalDate.of(2026, 12, 17), afterTheClose.tradeDate());
        assertEquals(LocalDate.of(2026, 12, 18), weekend.tradeDate());
        assertEquals(FakeClosingPriceProvider.SOURCE, weekend.source());
        assertTrue(at("2026-12-17T20:59:00Z").isConfigured());
    }

    @Test
    void weekendsAreNotTradingDays() {
        List<LocalDate> days = FakeClosingPriceProvider.tradingDays(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20));

        assertEquals(5, days.size());
        assertEquals(LocalDate.of(2026, 12, 18), FakeClosingPriceProvider.sessionOnOrBefore(LocalDate.of(2026, 12, 20)));
        assertFalse(FakeClosingPriceProvider.isTradingDay(LocalDate.of(2026, 12, 19)));
    }

    // Prices wander like stocks do: they move every day, by a few percent a month, and stay near a
    // believable level instead of drifting to zero or to the moon.
    @Test
    void pricesMoveRealisticallyAndStaySensible() {
        FakeClosingPriceProvider prices = at("2026-12-17T22:00:00Z");
        List<Double> monthlyMoves = new ArrayList<>();
        for (String ticker : List.of("AAPL", "XOM", "KO", "TSLA", "ZZZZ", "O", "NEE", "JPM")) {
            Map<LocalDate, BigDecimal> year = prices.closes(ticker, LocalDate.of(2026, 1, 2), LocalDate.of(2026, 12, 17));
            List<BigDecimal> closes = new ArrayList<>(year.values());
            assertTrue(closes.size() > 240);
            assertTrue(closes.stream().allMatch(c -> c.doubleValue() >= 1 && c.doubleValue() < 5000), ticker);
            for (int i = 21; i < closes.size(); i += 21) {
                monthlyMoves.add(Math.abs(closes.get(i).doubleValue() / closes.get(i - 21).doubleValue() - 1));
            }
            assertTrue(closes.stream().distinct().count() > 200, ticker);
        }
        double average = monthlyMoves.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        assertTrue(average > 0.02 && average < 0.15, "average monthly move " + average);
        double apple = prices.close("AAPL", LocalDate.of(2026, 12, 17)).doubleValue();
        assertTrue(apple > 120 && apple < 450, "AAPL at " + apple);
    }
}
