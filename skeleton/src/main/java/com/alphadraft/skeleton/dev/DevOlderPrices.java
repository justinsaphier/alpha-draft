package com.alphadraft.skeleton.dev;

import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.StockRepository;
import com.alphadraft.skeleton.research.StockStatsService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

// Gives every stock in dev mode more than a year of simulated closes, so the 1Y chart and the 52-week
// high have something to show. The demo leagues only need nine months (DemoDataSeeder), so this adds
// the older closes before whatever is there. The simulation depends only on the ticker and the date,
// so the two pieces join up exactly. It never adds closes after existing ones: months are scored on the
// latest close, and only DevPriceHistory may move that forward.
@Component
@Profile("dev")
public class DevOlderPrices {

    static final int DAYS = 400;

    private static final Logger log = LoggerFactory.getLogger(DevOlderPrices.class);
    private static final int BATCH = 1000;
    private static final String INSERT =
            "insert into daily_prices (stock_id, trade_date, close_price, source) values (?, ?, ?, ?)";

    private final JdbcTemplate jdbc;
    private final StockRepository stocks;
    private final FakeClosingPriceProvider prices;
    private final DevClock clock;
    private final StockStatsService stats;
    private final boolean enabled;

    public DevOlderPrices(JdbcTemplate jdbc, StockRepository stocks, FakeClosingPriceProvider prices, DevClock clock,
                          StockStatsService stats, @Value("${app.dev.seed:true}") boolean enabled) {
        this.jdbc = jdbc;
        this.stocks = stocks;
        this.prices = prices;
        this.clock = clock;
        this.stats = stats;
        this.enabled = enabled;
    }

    // Runs before or after the demo seeder: with no closes yet there is nothing to add to, so it
    // starts from the day before the demo story begins.
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!enabled) {
            return;
        }
        int added = fill();
        if (added > 0) {
            log.info("Simulated {} older closing prices so charts reach back a year", added);
        }
    }

    int fill() {
        LocalDate today = LocalDate.ofInstant(clock.realTime(), FakeClosingPriceProvider.MARKET_ZONE);
        LocalDate from = today.minusDays(DAYS);
        LocalDate demoStart = today.withDayOfMonth(1).minusMonths(9);
        Map<Integer, LocalDate> oldest = new HashMap<>();
        jdbc.query("select stock_id, min(trade_date) from daily_prices group by stock_id", row -> {
            oldest.put(row.getInt(1), row.getObject(2, LocalDate.class));
        });
        List<Object[]> rows = new ArrayList<>();
        int added = 0;
        for (Stock stock : stocks.findAll()) {
            LocalDate to = oldest.getOrDefault(stock.getId(), demoStart).minusDays(1);
            // A few days short is as good as full; only a real gap is worth filling.
            if (!from.plusDays(20).isBefore(to)) {
                continue;
            }
            for (Map.Entry<LocalDate, BigDecimal> close : prices.closes(stock.getTicker(), from, to).entrySet()) {
                rows.add(new Object[] {stock.getId(), close.getKey(), close.getValue().setScale(4, RoundingMode.HALF_UP),
                        FakeClosingPriceProvider.SOURCE});
            }
            if (rows.size() >= BATCH) {
                added += write(rows);
            }
        }
        added += write(rows);
        stats.invalidate();
        return added;
    }

    private int write(List<Object[]> rows) {
        if (!rows.isEmpty()) {
            jdbc.batchUpdate(INSERT, rows);
        }
        int written = rows.size();
        rows.clear();
        return written;
    }
}
