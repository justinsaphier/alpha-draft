package com.alphadraft.skeleton.dev;

import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.price.PriceRefreshFinished;
import com.alphadraft.skeleton.repository.StockRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

// Writes simulated daily closes (FakeClosingPriceProvider) for every stock straight into daily_prices,
// many days at a time. The end-of-day job stores one day per run, which is right for a server that
// runs every evening but not for months of demo history or a laptop that was closed for a week.
@Component
@Profile("dev")
public class DevPriceHistory {

    private static final Logger log = LoggerFactory.getLogger(DevPriceHistory.class);
    private static final int BATCH = 1000;
    private static final String INSERT =
            "insert into daily_prices (stock_id, trade_date, close_price, source) values (?, ?, ?, ?)";

    private final JdbcTemplate jdbc;
    private final StockRepository stocks;
    private final FakeClosingPriceProvider prices;
    private final DevClock clock;
    private final ApplicationEventPublisher events;

    public DevPriceHistory(JdbcTemplate jdbc, StockRepository stocks, FakeClosingPriceProvider prices, DevClock clock,
                           ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.stocks = stocks;
        this.prices = prices;
        this.clock = clock;
        this.events = events;
    }

    // Stores every stock's closes from one date to another, skipping days a stock already has. Returns
    // how many closes were added.
    public int fill(LocalDate from, LocalDate to) {
        Map<Integer, LocalDate> newest = newestByStock();
        List<Object[]> rows = new ArrayList<>();
        int added = 0;
        for (Stock stock : stocks.findAll()) {
            LocalDate last = newest.get(stock.getId());
            LocalDate start = last == null || last.isBefore(from) ? from : last.plusDays(1);
            if (start.isAfter(to)) {
                continue;
            }
            for (Map.Entry<LocalDate, BigDecimal> close : prices.closes(stock.getTicker(), start, to).entrySet()) {
                rows.add(new Object[] {stock.getId(), close.getKey(), close.getValue().setScale(4, RoundingMode.HALF_UP),
                        FakeClosingPriceProvider.SOURCE});
                if (rows.size() == BATCH) {
                    added += write(rows);
                }
            }
        }
        return added + write(rows);
    }

    // Removes closes from this date on, so a replay can write them again in order.
    public int deleteFrom(LocalDate from) {
        return jdbc.update("delete from daily_prices where trade_date >= ?", from);
    }

    // Brings every stock up to the last finished session after the server was off, a month at a time.
    // After each month the leagues get the same signal as after a real refresh, so a month that ended
    // while the laptop was closed is scored on its own month-end prices.
    public int catchUp() {
        LocalDate through = FakeClosingPriceProvider.lastCompletedSession(clock.realTime());
        LocalDate newest = jdbc.queryForObject("select max(trade_date) from daily_prices", LocalDate.class);
        LocalDate from = newest == null ? through.minusDays(30) : newest.plusDays(1);
        int added = 0;
        for (YearMonth month = YearMonth.from(from); !month.isAfter(YearMonth.from(through)); month = month.plusMonths(1)) {
            LocalDate end = month.atEndOfMonth().isBefore(through) ? month.atEndOfMonth() : through;
            int stored = fill(from.isAfter(month.atDay(1)) ? from : month.atDay(1), end);
            if (stored > 0) {
                added += stored;
                events.publishEvent(new PriceRefreshFinished(stored));
            }
        }
        if (added > 0) {
            log.info("Simulated {} closing prices to bring the dev market up to {}", added, through);
        }
        return added;
    }

    private Map<Integer, LocalDate> newestByStock() {
        Map<Integer, LocalDate> newest = new HashMap<>();
        jdbc.query("select stock_id, max(trade_date) from daily_prices group by stock_id",
                row -> {
                    newest.put(row.getInt(1), row.getObject(2, LocalDate.class));
                });
        return newest;
    }

    private int write(List<Object[]> rows) {
        if (rows.isEmpty()) {
            return 0;
        }
        jdbc.batchUpdate(INSERT, rows);
        int written = rows.size();
        rows.clear();
        return written;
    }
}
