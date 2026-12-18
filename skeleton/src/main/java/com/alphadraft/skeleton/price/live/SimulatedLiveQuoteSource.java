package com.alphadraft.skeleton.price.live;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;

// FOR THE DEV PROFILE ONLY: made-up trades, so live prices tick on a laptop without a Finnhub key,
// at any hour. LivePriceConfig creates it under @Profile("dev") and nowhere else, so production
// can never show simulated prices.
//
// Every watched ticker trades every 250-1000 ms. The price is a small random walk that is pulled
// back toward the latest stored close, so it stays near real levels; a stock with no close yet
// gets a made-up level between $50 and $450. Each ticker has its own random sequence derived from
// the seed (app.live.simulated.seed), so with a fixed seed a ticker's prices repeat run after run.
public class SimulatedLiveQuoteSource implements LiveQuoteSource {

    public static final String NAME = "simulated";

    static final long MIN_GAP_MS = 250;
    static final long MAX_GAP_MS = 1000;
    private static final Duration LOOP = Duration.ofMillis(50);

    private final Function<String, Optional<BigDecimal>> referencePrice;
    private final LiveScheduler scheduler;
    private final AutoCloseable schedulerOwner;
    private final Clock clock;
    private final long seed;
    private final int maxSymbols;

    private volatile List<String> tickers = List.of();
    private volatile boolean running;
    // Only touched on the scheduler thread.
    private final Map<String, Walk> walks = new HashMap<>();
    private final Map<String, Instant> nextTrade = new HashMap<>();
    private LiveTradeListener listener;
    private LiveScheduler.Task loop;

    SimulatedLiveQuoteSource(Function<String, Optional<BigDecimal>> referencePrice, LiveScheduler scheduler,
                             AutoCloseable schedulerOwner, Clock clock, long seed, int maxSymbols) {
        this.referencePrice = referencePrice;
        this.scheduler = scheduler;
        this.schedulerOwner = schedulerOwner;
        this.clock = clock;
        this.seed = seed;
        this.maxSymbols = maxSymbols;
    }

    public static SimulatedLiveQuoteSource create(Function<String, Optional<BigDecimal>> referencePrice, Clock clock,
                                                  long seed, int maxSymbols) {
        ExecutorLiveScheduler scheduler = new ExecutorLiveScheduler("live-simulated", 1);
        return new SimulatedLiveQuoteSource(referencePrice, scheduler, scheduler, clock, seed, maxSymbols);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean isConnected() {
        return running;
    }

    @Override
    public int maxSymbols() {
        return maxSymbols;
    }

    @Override
    public void start(LiveTradeListener tradeListener) {
        scheduler.execute(() -> {
            if (loop != null) {
                return;
            }
            listener = tradeListener;
            running = true;
            loop = scheduler.scheduleWithFixedDelay(this::tick, Duration.ZERO, LOOP);
        });
    }

    @Override
    public void subscribe(List<String> watched) {
        tickers = List.copyOf(watched);
    }

    // Trades for every watched ticker whose next trade is due. A ticker trades as soon as it is
    // first watched, so a page shows a live price right away.
    void tick() {
        if (!running) {
            return;
        }
        Instant now = clock.instant();
        Set<String> watched = new HashSet<>(tickers);
        walks.keySet().retainAll(watched);
        nextTrade.keySet().retainAll(watched);
        for (String ticker : tickers) {
            Instant due = nextTrade.get(ticker);
            if (due != null && now.isBefore(due)) {
                continue;
            }
            Walk walk = walks.computeIfAbsent(ticker, t -> new Walk(t, seed, anchor(t)));
            BigDecimal price = walk.next();
            nextTrade.put(ticker, now.plusMillis(walk.gapMillis()));
            listener.onTrade(ticker, price, now);
        }
    }

    private BigDecimal anchor(String ticker) {
        return referencePrice.apply(ticker)
                .filter(p -> p.signum() > 0)
                .orElseGet(() -> BigDecimal.valueOf(50 + Math.floorMod(ticker.hashCode(), 400)));
    }

    @Override
    public void close() {
        running = false;
        scheduler.execute(() -> {
            if (loop != null) {
                loop.cancel();
            }
        });
        if (schedulerOwner != null) {
            scheduler.schedule(() -> {
                try {
                    schedulerOwner.close();
                } catch (Exception e) {
                    // Shutting down anyway.
                }
            }, Duration.ofMillis(100));
        }
    }

    // One ticker's made-up price path. Pure: the same ticker, seed and anchor give the same prices.
    static final class Walk {

        // About 0.04% per trade, pulled back toward the anchor by 0.2% of the gap each trade.
        private static final double VOLATILITY = 0.0004;
        private static final double PULL = 0.002;

        private final Random random;
        private final double anchor;
        private double price;

        Walk(String ticker, long seed, BigDecimal anchor) {
            this.random = new Random(seed ^ (ticker.hashCode() * 0x9E3779B97F4A7C15L));
            this.anchor = anchor.doubleValue();
            this.price = this.anchor;
        }

        BigDecimal next() {
            price = price * (1 + VOLATILITY * random.nextGaussian()) + PULL * (anchor - price);
            price = Math.max(0.01, price);
            return BigDecimal.valueOf(price).setScale(2, RoundingMode.HALF_UP);
        }

        long gapMillis() {
            return MIN_GAP_MS + (long) (random.nextDouble() * (MAX_GAP_MS - MIN_GAP_MS));
        }
    }
}
