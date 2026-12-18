package com.alphadraft.skeleton.price.live;

import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.price.PriceRefreshFinished;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.repository.StockRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// The stored closes live quotes are measured against, held in memory so a tick never needs a
// query: for each ticker its latest close and the close before that. It also knows the stock
// pool, to tell real tickers from typos. LivePriceService reloads it every few minutes, and it
// reloads itself as soon as a price refresh finishes. An empty pool counts as not loaded yet and
// is looked up again on the next use (at most every RETRY_NANOS): on a fresh database the stocks
// are seeded after this first loads, and every ticker must not read as unknown until the next
// scheduled reload.
@Component
public class LiveCloseBook {

    // latest is the most recent stored close; previous the one before it (null if there is none).
    public record Closes(BigDecimal latest, LocalDate latestDate, BigDecimal previous, LocalDate previousDate) {

        // The close a trade on this New York day is measured against: the latest close dated
        // before that day. Null when no such close is stored.
        public BigDecimal before(LocalDate day) {
            if (latestDate.isBefore(day)) {
                return latest;
            }
            if (previousDate != null && previousDate.isBefore(day)) {
                return previous;
            }
            return null;
        }

        // A stored close stands for the price at 4 PM New York time on its trading day.
        public Instant latestAt() {
            return closeTime(latestDate);
        }
    }

    private static final Logger log = LoggerFactory.getLogger(LiveCloseBook.class);

    private final StockRepository stocks;
    private final DailyPriceRepository prices;
    private final LiveCloseQueries queries;

    // While nothing has loaded yet (a failed load, or an empty pool), it is retried at most this often.
    static final long RETRY_NANOS = 30_000_000_000L;

    private volatile Map<String, Closes> closes = Map.of();
    private volatile Set<String> pool = Set.of();
    private volatile boolean loaded;
    private volatile long lastAttempt;
    private final long retryNanos;

    @Autowired
    public LiveCloseBook(StockRepository stocks, DailyPriceRepository prices, LiveCloseQueries queries) {
        this(stocks, prices, queries, RETRY_NANOS);
    }

    LiveCloseBook(StockRepository stocks, DailyPriceRepository prices, LiveCloseQueries queries, long retryNanos) {
        this.stocks = stocks;
        this.prices = prices;
        this.queries = queries;
        this.retryNanos = retryNanos;
    }

    public static Instant closeTime(LocalDate day) {
        return day.atTime(16, 0).atZone(MarketSession.NEW_YORK).toInstant();
    }

    public Optional<Closes> closes(String ticker) {
        ensureLoaded();
        return Optional.ofNullable(closes.get(ticker));
    }

    public Optional<BigDecimal> latestClose(String ticker) {
        return closes(ticker).map(Closes::latest);
    }

    // True if the ticker is in the stock pool (case-sensitive; callers upper-case first). Until the
    // pool has loaded (just after a cold start, or while the database is unreachable) every ticker
    // gets the benefit of the doubt: a typo costs one wasted subscription, but calling a real stock
    // unknown would leave that page without live prices until its stream reconnects.
    public boolean isInPool(String ticker) {
        ensureLoaded();
        return !loaded || pool.contains(ticker);
    }

    @EventListener
    public void onPricesRefreshed(PriceRefreshFinished event) {
        reload();
    }

    // Two queries plus the stock list. A failure (say, the database is asleep) keeps the old data.
    public synchronized void reload() {
        lastAttempt = System.nanoTime();
        try {
            Map<Integer, String> tickers = new HashMap<>();
            Set<String> names = new HashSet<>();
            for (Stock stock : stocks.findAll()) {
                String ticker = stock.getTicker().toUpperCase(Locale.ROOT);
                tickers.put(stock.getId(), ticker);
                names.add(ticker);
            }
            Map<Integer, DailyPrice> previous = new HashMap<>();
            for (DailyPrice price : queries.findCloseBeforeLatestForEachStock()) {
                previous.put(price.getStockId(), price);
            }
            Map<String, Closes> next = new HashMap<>();
            for (DailyPrice latest : prices.findLatestForEachStock()) {
                String ticker = tickers.get(latest.getStockId());
                if (ticker == null) {
                    continue;
                }
                DailyPrice before = previous.get(latest.getStockId());
                next.put(ticker, new Closes(LiveQuote.scale(latest.getClosePrice()), latest.getTradeDate(),
                        before == null ? null : LiveQuote.scale(before.getClosePrice()),
                        before == null ? null : before.getTradeDate()));
            }
            closes = Map.copyOf(next);
            pool = Set.copyOf(names);
            loaded = !names.isEmpty();
        } catch (RuntimeException e) {
            log.warn("Could not load the stored closes for live prices: {}", e.getMessage());
        }
    }

    // Synchronized with reload, so a request that arrives during the first load (on the startup
    // thread) waits for it instead of reading the still-empty book.
    private void ensureLoaded() {
        if (loaded) {
            return;
        }
        synchronized (this) {
            if (!loaded && (lastAttempt == 0 || System.nanoTime() - lastAttempt >= retryNanos)) {
                reload();
            }
        }
    }
}
