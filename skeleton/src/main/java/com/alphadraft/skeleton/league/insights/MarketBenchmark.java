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
import java.util.stream.IntStream;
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
    // So no month end is before this day, even in February.
    private static final int FIRST_LATE_DAY = 28 - DAYS_BACK;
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
        List<YearMonth> wanted = IntStream.range(0, months).mapToObj(first::plusMonths).toList();
        List<YearMonth> missing = wanted.stream().filter(month -> !known.containsKey(month)).toList();
        if (!missing.isEmpty()) {
            Map<YearMonth, Map<Integer, BigDecimal>> ends =
                    monthEnds(missing.get(0).minusMonths(1), missing.get(missing.size() - 1));
            for (YearMonth month : missing) {
                Double points = points(ends.getOrDefault(month.minusMonths(1), Map.of()), ends.getOrDefault(month, Map.of()));
                if (points != null) {
                    known.put(month, points);
                }
            }
        }
        List<Double> out = new ArrayList<>();
        wanted.forEach(month -> out.add(known.get(month)));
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

    // Each stock's last close in each month, if it is close enough to the month's end.
    private Map<YearMonth, Map<Integer, BigDecimal>> monthEnds(YearMonth from, YearMonth to) {
        Map<YearMonth, Map<Integer, BigDecimal>> out = new HashMap<>();
        Map<YearMonth, Map<Integer, LocalDate>> newest = new HashMap<>();
        for (Object[] row : queries.closesLateInMonth(from.atDay(1), to.atEndOfMonth(), FIRST_LATE_DAY)) {
            Integer stockId = (Integer) row[0];
            LocalDate day = (LocalDate) row[1];
            YearMonth month = YearMonth.from(day);
            if (day.isBefore(month.atEndOfMonth().minusDays(DAYS_BACK))) {
                continue;
            }
            LocalDate last = newest.computeIfAbsent(month, m -> new HashMap<>()).merge(stockId, day,
                    (a, b) -> a.isAfter(b) ? a : b);
            if (last.equals(day)) {
                out.computeIfAbsent(month, m -> new HashMap<>()).put(stockId, (BigDecimal) row[2]);
            }
        }
        return out;
    }
}
