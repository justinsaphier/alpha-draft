package com.alphadraft.skeleton.research;

import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.price.PriceRefreshFinished;
import com.alphadraft.skeleton.research.ResearchCloseQueries.ReferenceDays;
import com.alphadraft.skeleton.research.ResearchCloseQueries.StockClose;
import com.alphadraft.skeleton.repository.StockRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

// The stock pool's numbers: each stock's latest close and its returns. They change once a day, when
// the closing prices are refreshed, so they are worked out once and kept until a refresh finishes.
@Service
public class StockStatsService {

    // Returns are percentages (6.2 means +6.2%); null when the stored prices do not reach back far enough.
    public record StatsRow(int stockId, String ticker, String name, String sector, BigDecimal lastClose,
                           LocalDate lastCloseDate, Double week, Double month, Double threeMonth, Double ytd) {
    }

    private record Stats(BigDecimal lastClose, LocalDate lastCloseDate, Double week, Double month, Double threeMonth,
                         Double ytd) {
    }

    private record Cached(Map<Integer, Stats> stats, long loadedAt) {
    }

    private static final Stats NONE = new Stats(null, null, null, null, null, null);

    // A refresh that fails part-way stores some closes but never reports that it finished, so the
    // numbers are also worked out again after this long.
    private static final long MAX_AGE_NANOS = Duration.ofMinutes(30).toNanos();

    private final StockRepository stocks;
    private final ResearchCloseQueries closes;

    private volatile Cached cached;
    // Counts invalidations, so a load that started before one is not kept after it.
    private volatile int generation;

    public StockStatsService(StockRepository stocks, ResearchCloseQueries closes) {
        this.stocks = stocks;
        this.closes = closes;
    }

    // One row per stock in the pool. The names come fresh from the pool, so an admin's edit shows at once.
    public List<StatsRow> all() {
        Map<Integer, Stats> stats = stats();
        List<StatsRow> rows = new ArrayList<>();
        for (Stock stock : stocks.findAll()) {
            Stats s = stats.getOrDefault(stock.getId(), NONE);
            rows.add(new StatsRow(stock.getId(), stock.getTicker(), stock.getName(), stock.getSector(), s.lastClose(),
                    s.lastCloseDate(), s.week(), s.month(), s.threeMonth(), s.ytd()));
        }
        return rows;
    }

    @EventListener
    public void onPricesRefreshed(PriceRefreshFinished event) {
        invalidate();
    }

    public synchronized void invalidate() {
        generation++;
        cached = null;
    }

    private Map<Integer, Stats> stats() {
        Cached current = cached;
        if (current != null && System.nanoTime() - current.loadedAt() < MAX_AGE_NANOS) {
            return current.stats();
        }
        return loadOnce();
    }

    // Several people opening the pool right after a refresh share one load.
    private final Object loading = new Object();

    private Map<Integer, Stats> loadOnce() {
        synchronized (loading) {
            Cached current = cached;
            if (current != null && System.nanoTime() - current.loadedAt() < MAX_AGE_NANOS) {
                return current.stats();
            }
            int startedAt = generation;
            Map<Integer, Stats> loaded = load();
            synchronized (this) {
                // No prices at all means they are still being loaded, so look again next time.
                if (generation == startedAt && !loaded.isEmpty()) {
                    cached = new Cached(loaded, System.nanoTime());
                }
            }
            return loaded;
        }
    }

    // Three queries for the whole pool. Stocks are grouped by their newest trading day, which is the
    // same one for all of them except while a refresh runs or when a stock was missed.
    private Map<Integer, Stats> load() {
        Map<LocalDate, List<Integer>> stocksByNewest = new HashMap<>();
        for (Object[] row : closes.findNewestDays()) {
            stocksByNewest.computeIfAbsent((LocalDate) row[1], day -> new ArrayList<>()).add(((Number) row[0]).intValue());
        }
        Map<Integer, Stats> out = new HashMap<>();
        stocksByNewest.forEach((newest, stockIds) -> loadGroup(newest, stockIds, out));
        return Map.copyOf(out);
    }

    private void loadGroup(LocalDate newest, Collection<Integer> stockIds, Map<Integer, Stats> out) {
        LocalDate week = Returns.weekStart(newest);
        LocalDate month = Returns.monthStart(newest);
        LocalDate threeMonth = Returns.threeMonthStart(newest);
        LocalDate year = Returns.yearStart(newest);
        LocalDate from = (threeMonth.isBefore(year) ? threeMonth : year).minusDays(30);
        List<ReferenceDays> references = closes.findReferenceDays(stockIds, week, month, threeMonth, year, from);

        Set<LocalDate> days = new HashSet<>(Set.of(newest));
        for (ReferenceDays reference : references) {
            for (LocalDate day : new LocalDate[] {reference.getWeek(), reference.getMonth(), reference.getThreeMonth(),
                    reference.getYear()}) {
                if (day != null) {
                    days.add(day);
                }
            }
        }
        Map<Integer, Map<LocalDate, BigDecimal>> prices = new HashMap<>();
        for (StockClose close : closes.findCloses(days, stockIds)) {
            prices.computeIfAbsent(close.getStockId(), id -> new HashMap<>()).put(close.getTradeDate(), close.getClosePrice());
        }
        for (ReferenceDays reference : references) {
            Map<LocalDate, BigDecimal> own = prices.getOrDefault(reference.getStockId(), Map.of());
            BigDecimal last = own.get(newest);
            out.put(reference.getStockId(), new Stats(last, newest,
                    since(own, reference.getWeek(), week, last), since(own, reference.getMonth(), month, last),
                    since(own, reference.getThreeMonth(), threeMonth, last), since(own, reference.getYear(), year, last)));
        }
    }

    private static Double since(Map<LocalDate, BigDecimal> prices, LocalDate found, LocalDate wanted, BigDecimal last) {
        return Returns.reaches(found, wanted) ? Returns.percent(prices.get(found), last) : null;
    }
}
