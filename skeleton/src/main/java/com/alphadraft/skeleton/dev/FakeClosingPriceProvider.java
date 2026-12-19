package com.alphadraft.skeleton.dev;

import com.alphadraft.skeleton.price.ClosingPrice;
import com.alphadraft.skeleton.price.ClosingPriceProvider;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// Simulated closing prices for the dev profile, so the price refresh, live scores and charts all work
// offline with no API key. Every weekday is a trading day (no holidays) and the market closes at 4 PM
// New York time, as in EndOfDayPriceJob.
//
// Each stock follows a random walk that starts from a believable price on START: a market move shared
// by every stock that day, times the stock's beta, plus a move of its own, gently pulled back towards
// its usual level so prices stay sensible however long dev mode is used. The moves come from a hash of
// the ticker and the date, so a stock's close on a day never changes: a reset rebuilds the same history
// and two developers see the same numbers.
public class FakeClosingPriceProvider implements ClosingPriceProvider {

    public static final String SOURCE = "simulated";
    public static final ZoneId MARKET_ZONE = ZoneId.of("America/New_York");
    static final LocalTime MARKET_CLOSE = LocalTime.of(16, 0);
    static final LocalDate START = LocalDate.of(2025, 1, 2);

    private static final double MARKET_DRIFT = 0.0003;
    private static final double MARKET_VOLATILITY = 0.009;
    private static final double PULL_BACK = 0.004;

    // Rough price levels for the names a developer will look for first. Anything else gets a level
    // between $15 and $500 from its ticker.
    private static final Map<String, Double> KNOWN_LEVELS = Map.ofEntries(
            Map.entry("AAPL", 230.0), Map.entry("MSFT", 430.0), Map.entry("NVDA", 140.0), Map.entry("AVGO", 230.0),
            Map.entry("ORCL", 190.0), Map.entry("CRM", 280.0), Map.entry("AMD", 140.0), Map.entry("ADBE", 420.0),
            Map.entry("JPM", 240.0), Map.entry("BRK.B", 470.0), Map.entry("V", 330.0), Map.entry("MA", 540.0),
            Map.entry("BAC", 44.0), Map.entry("GS", 600.0), Map.entry("MS", 130.0), Map.entry("WFC", 70.0),
            Map.entry("SPGI", 510.0), Map.entry("PLD", 110.0), Map.entry("AMT", 200.0), Map.entry("EQIX", 900.0),
            Map.entry("O", 55.0), Map.entry("LLY", 800.0), Map.entry("UNH", 520.0), Map.entry("JNJ", 155.0),
            Map.entry("PG", 165.0), Map.entry("KO", 68.0), Map.entry("COST", 950.0), Map.entry("WMT", 95.0),
            Map.entry("PEP", 145.0), Map.entry("ABBV", 190.0), Map.entry("MRK", 95.0), Map.entry("PFE", 25.0),
            Map.entry("TMO", 520.0), Map.entry("ISRG", 520.0), Map.entry("XOM", 110.0), Map.entry("CVX", 155.0),
            Map.entry("COP", 100.0), Map.entry("EOG", 125.0), Map.entry("SLB", 40.0), Map.entry("LIN", 450.0),
            Map.entry("SHW", 360.0), Map.entry("FCX", 40.0), Map.entry("NEM", 50.0), Map.entry("ECL", 250.0),
            Map.entry("APD", 300.0), Map.entry("AMZN", 210.0), Map.entry("TSLA", 330.0), Map.entry("HD", 400.0),
            Map.entry("MCD", 300.0), Map.entry("NKE", 75.0), Map.entry("SBUX", 95.0), Map.entry("CAT", 380.0),
            Map.entry("GE", 200.0), Map.entry("BA", 175.0), Map.entry("UBER", 75.0), Map.entry("HON", 220.0),
            Map.entry("UNP", 235.0), Map.entry("RTX", 125.0), Map.entry("GOOGL", 180.0), Map.entry("GOOG", 182.0),
            Map.entry("META", 600.0), Map.entry("NFLX", 900.0), Map.entry("DIS", 110.0), Map.entry("TMUS", 240.0),
            Map.entry("CMCSA", 37.0), Map.entry("T", 27.0), Map.entry("VZ", 42.0), Map.entry("NEE", 70.0),
            Map.entry("SO", 88.0), Map.entry("DUK", 115.0));

    private final Clock clock;

    public FakeClosingPriceProvider(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    // The close of the last session that has finished, like a real feed after 4 PM.
    @Override
    public Optional<ClosingPrice> latestClose(String ticker) {
        LocalDate session = lastCompletedSession(clock.instant());
        return Optional.of(new ClosingPrice(session, close(ticker, session), SOURCE));
    }

    public static boolean isTradingDay(LocalDate day) {
        DayOfWeek weekday = day.getDayOfWeek();
        return weekday != DayOfWeek.SATURDAY && weekday != DayOfWeek.SUNDAY;
    }

    // The trading day on or before this day.
    public static LocalDate sessionOnOrBefore(LocalDate day) {
        LocalDate session = day;
        while (!isTradingDay(session)) {
            session = session.minusDays(1);
        }
        return session;
    }

    // The latest session whose 4 PM close has passed at this moment.
    public static LocalDate lastCompletedSession(Instant at) {
        ZonedDateTime market = at.atZone(MARKET_ZONE);
        LocalDate today = market.toLocalDate();
        if (isTradingDay(today) && !market.toLocalTime().isBefore(MARKET_CLOSE)) {
            return today;
        }
        return sessionOnOrBefore(today.minusDays(1));
    }

    public static List<LocalDate> tradingDays(LocalDate from, LocalDate to) {
        List<LocalDate> days = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            if (isTradingDay(day)) {
                days.add(day);
            }
        }
        return days;
    }

    // The close on a day; on a weekend, the Friday close before it. The walk begins on START.
    public BigDecimal close(String ticker, LocalDate day) {
        LocalDate session = sessionOnOrBefore(day.isBefore(START) ? START : day);
        return closes(ticker, session, session).get(session);
    }

    // Closes for every trading day from one date to another, walking the path once.
    public Map<LocalDate, BigDecimal> closes(String ticker, LocalDate from, LocalDate to) {
        long key = tickerKey(ticker);
        double level = level(ticker, key);
        double beta = 0.6 + 0.8 * uniform(key ^ 0x2545F4914F6CDD1DL);
        double ownVolatility = 0.008 + 0.016 * uniform(key ^ 0x1B873593L);
        Map<LocalDate, BigDecimal> out = new LinkedHashMap<>();
        double deviation = 0;
        for (LocalDate day = START; !day.isAfter(to); day = day.plusDays(1)) {
            if (!isTradingDay(day)) {
                continue;
            }
            if (day.isAfter(START)) {
                long epochDay = day.toEpochDay();
                double market = MARKET_DRIFT + MARKET_VOLATILITY * gaussian(mix(epochDay * 0x9E3779B97F4A7C15L));
                double own = ownVolatility * gaussian(mix(key + epochDay * 0xC2B2AE3D27D4EB4FL));
                deviation = deviation * (1 - PULL_BACK) + beta * market + own;
            }
            if (!day.isBefore(from)) {
                double price = Math.max(1, level * Math.exp(deviation));
                out.put(day, BigDecimal.valueOf(price).setScale(2, RoundingMode.HALF_UP));
            }
        }
        return out;
    }

    private static double level(String ticker, long key) {
        Double known = KNOWN_LEVELS.get(ticker.toUpperCase());
        if (known != null) {
            return known;
        }
        return 15 * Math.pow(500.0 / 15, uniform(key ^ 0x632BE59BD9B4E019L));
    }

    private static long tickerKey(String ticker) {
        long hash = 1125899906842597L;
        for (char c : ticker.toUpperCase().toCharArray()) {
            hash = 31 * hash + c;
        }
        return mix(hash);
    }

    // SplitMix64's finaliser: spreads nearby inputs into unrelated outputs.
    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    // A number strictly between 0 and 1.
    private static double uniform(long key) {
        return ((mix(key) >>> 11) + 0.5) / (1L << 53);
    }

    // A standard normal draw (Box-Muller).
    private static double gaussian(long key) {
        double u1 = uniform(key);
        double u2 = uniform(key ^ 0x5851F42D4C957F2DL);
        return Math.sqrt(-2 * Math.log(u1)) * Math.cos(2 * Math.PI * u2);
    }
}
