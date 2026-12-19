package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.DailyPrice;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

// Last closes and trailing returns of a set of stocks, from the stored daily closes.
@Component
public class RosterPrices {

    // A stock's last close and its returns in percent; a return is null without prices that far back.
    public record Quote(BigDecimal price, Double return1m, Double return3m) {
    }

    // Several stocks' returns in percent over the same days. period reads "over 3 months" or "since Nov 16".
    public record Momentum(Map<Integer, Double> returns, String period) {
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US);
    private static final int BOT_MONTHS = 3;
    // How far back a close still counts as the last one. Keeps the read small however much history there is.
    private static final int STALE_DAYS = 100;
    private static final int MANY = 100;

    private final RosterPriceRepository prices;
    private final Clock clock;

    public RosterPrices(RosterPriceRepository prices, Clock clock) {
        this.prices = prices;
        this.clock = clock;
    }

    public Map<Integer, Quote> quotes(Collection<Integer> stockIds) {
        Map<Integer, DailyPrice> latest = closesOn(stockIds, today());
        if (latest.isEmpty()) {
            return Map.of();
        }
        LocalDate newest = newest(latest.values());
        Map<Integer, DailyPrice> month = closesOn(stockIds, newest.minusMonths(1));
        Map<Integer, DailyPrice> quarter = closesOn(stockIds, newest.minusMonths(BOT_MONTHS));
        Map<Integer, Quote> out = new HashMap<>();
        latest.forEach((id, close) -> out.put(id, new Quote(close.getClosePrice(),
                percent(month.get(id), close), percent(quarter.get(id), close))));
        return out;
    }

    // Each stock's last close on or shortly before a day.
    public Map<Integer, DailyPrice> lastCloses(Collection<Integer> stockIds, LocalDate day) {
        return closesOn(stockIds, day);
    }

    public Optional<BigDecimal> lastClose(int stockId) {
        return Optional.ofNullable(closesOn(List.of(stockId), today()).get(stockId)).map(DailyPrice::getClosePrice);
    }

    // Returns over three months, or, while the app has less history than that, since the first day
    // every one of these stocks has a price: both sides of a trade are always measured over the same
    // days. Empty when a stock has no history to measure.
    public Optional<Momentum> momentum(Collection<Integer> stockIds) {
        Map<Integer, DailyPrice> latest = closesOn(stockIds, today());
        if (!latest.keySet().containsAll(stockIds)) {
            return Optional.empty();
        }
        LocalDate newest = newest(latest.values());
        LocalDate from = newest.minusMonths(BOT_MONTHS);
        String period = "over 3 months";
        for (Object[] row : prices.firstCloses(stockIds)) {
            LocalDate first = (LocalDate) row[1];
            if (first.isAfter(from)) {
                from = first;
                period = "since " + DAY.format(first);
            }
        }
        if (!from.isBefore(newest)) {
            return Optional.empty();
        }
        Map<Integer, DailyPrice> start = closesOn(stockIds, from);
        Map<Integer, Double> returns = new HashMap<>();
        for (Integer id : stockIds) {
            Double value = percent(start.get(id), latest.get(id));
            if (value == null) {
                return Optional.empty();
            }
            returns.put(id, value);
        }
        return Optional.of(new Momentum(returns, period));
    }

    // Each stock's last close on or shortly before a day. Stocks without one are left out.
    private Map<Integer, DailyPrice> closesOn(Collection<Integer> stockIds, LocalDate day) {
        Map<Integer, DailyPrice> out = new HashMap<>();
        if (stockIds.isEmpty()) {
            return out;
        }
        boolean many = stockIds.size() > MANY;
        Set<Integer> wanted = new HashSet<>(stockIds);
        LocalDate from = day.minusDays(STALE_DAYS);
        Map<Integer, LocalDate> days = new HashMap<>();
        for (Object[] row : many ? prices.lastDaysOfAll(from, day) : prices.lastDays(stockIds, from, day)) {
            if (wanted.contains((Integer) row[0])) {
                days.put((Integer) row[0], (LocalDate) row[1]);
            }
        }
        if (!days.isEmpty()) {
            Set<LocalDate> dates = new HashSet<>(days.values());
            (many ? prices.allClosesOn(dates) : prices.closesOn(stockIds, dates)).stream()
                    .filter(price -> price.getTradeDate().equals(days.get(price.getStockId())))
                    .forEach(price -> out.put(price.getStockId(), price));
        }
        return out;
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), MoveCalendar.MARKET_ZONE);
    }

    private static LocalDate newest(Collection<DailyPrice> closes) {
        return closes.stream().map(DailyPrice::getTradeDate).max(LocalDate::compareTo).orElseThrow();
    }

    private static Double percent(DailyPrice start, DailyPrice end) {
        if (start == null || end == null || start.getClosePrice().signum() == 0) {
            return null;
        }
        return (end.getClosePrice().doubleValue() / start.getClosePrice().doubleValue() - 1) * 100;
    }
}
