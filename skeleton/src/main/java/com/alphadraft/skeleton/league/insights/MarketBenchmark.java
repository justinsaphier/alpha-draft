package com.alphadraft.skeleton.league.insights;

import com.alphadraft.skeleton.price.PriceRefreshFinished;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// What the market would have scored: the average stock in the pool, long in all six spots with the 2x
// on one. Worked out from the stored closes when asked for, so nothing extra is saved. Past months are
// the same for every league, so they are remembered.
@Component
public class MarketBenchmark {

    // Six spots, one of them counting twice.
    static final int SHARES = 7;
    // The last trading day is never further than this from the end of a month (a long weekend).
    private static final int DAYS_BACK = 5;
    // An average of fewer stocks than this is not the market.
    private static final int ENOUGH = 100;

    private final InsightQueries queries;
    private final Clock clock;
    private final Map<YearMonth, Double> known = new ConcurrentHashMap<>();

    MarketBenchmark(InsightQueries queries, Clock clock) {
        this.queries = queries;
        this.clock = clock;
    }

    // The points for each of these months, in order; null for a month without enough closes.
    List<Double> points(YearMonth first, int months) {
        Map<YearMonth, Map<Integer, BigDecimal>> ends = new HashMap<>();
        List<Double> out = new ArrayList<>();
        for (int m = 0; m < months; m++) {
            YearMonth month = first.plusMonths(m);
            Double points = known.get(month);
            if (points == null) {
                points = points(ends.computeIfAbsent(month.minusMonths(1), this::monthEnd),
                        ends.computeIfAbsent(month, this::monthEnd));
                if (points != null) {
                    known.put(month, points);
                }
            }
            out.add(points);
        }
        return out;
    }

    // New closes can only change months that ended lately (a late price), so older ones are kept.
    @EventListener
    public void onPrices(PriceRefreshFinished refreshed) {
        YearMonth recent = YearMonth.now(clock).minusMonths(1);
        known.keySet().removeIf(month -> !month.isBefore(recent));
    }

    private static Double points(Map<Integer, BigDecimal> start, Map<Integer, BigDecimal> end) {
        double total = 0;
        int counted = 0;
        for (Map.Entry<Integer, BigDecimal> close : end.entrySet()) {
            BigDecimal from = start.get(close.getKey());
            if (from != null && from.signum() > 0) {
                total += close.getValue().doubleValue() / from.doubleValue() - 1;
                counted++;
            }
        }
        return counted < ENOUGH ? null : SHARES * 100 * total / counted;
    }

    private Map<Integer, BigDecimal> monthEnd(YearMonth month) {
        LocalDate last = month.atEndOfMonth();
        Map<Integer, BigDecimal> out = new HashMap<>();
        queries.closesBetween(last.minusDays(DAYS_BACK), last)
                .forEach(close -> out.put(close.getStockId(), close.getClosePrice()));
        return out;
    }
}
