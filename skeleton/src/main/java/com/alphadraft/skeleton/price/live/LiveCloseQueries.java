package com.alphadraft.skeleton.price.live;

import com.alphadraft.skeleton.model.DailyPrice;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

// Read-only queries for live prices, kept apart from DailyPriceRepository so that interface (and
// its fakes in other tests) stay as they are.
public interface LiveCloseQueries extends Repository<DailyPrice, Long> {

    // For each stock, the close stored just before its latest one: what the latest close's daily
    // change is measured against. A fixed handful of grouped queries (usually three), not one
    // subquery per stored price: that form took minutes on a year of closes for 500 stocks.
    default List<DailyPrice> findCloseBeforeLatestForEachStock() {
        // Stocks grouped by their newest trading date. Nearly always one group: all refreshed together.
        Map<LocalDate, List<Integer>> stocksByNewest = new HashMap<>();
        for (Object[] row : findNewestTradeDateOfEachStock()) {
            stocksByNewest.computeIfAbsent((LocalDate) row[1], day -> new ArrayList<>()).add((Integer) row[0]);
        }
        Map<Integer, LocalDate> previousDay = new HashMap<>();
        stocksByNewest.forEach((newest, stockIds) -> {
            for (Object[] row : findNewestTradeDateBefore(stockIds, newest)) {
                previousDay.put((Integer) row[0], (LocalDate) row[1]);
            }
        });
        if (previousDay.isEmpty()) {
            return List.of();
        }
        return findByTradeDateInAndStockIdIn(new HashSet<>(previousDay.values()), previousDay.keySet()).stream()
                .filter(price -> price.getTradeDate().equals(previousDay.get(price.getStockId())))
                .toList();
    }

    // Each stock's newest trading date, as [stockId, tradeDate] pairs.
    @Query("select p.stockId, max(p.tradeDate) from DailyPrice p group by p.stockId")
    List<Object[]> findNewestTradeDateOfEachStock();

    // For these stocks, the newest trading date before the given day, as [stockId, tradeDate] pairs.
    @Query("select p.stockId, max(p.tradeDate) from DailyPrice p"
            + " where p.stockId in :stockIds and p.tradeDate < :before group by p.stockId")
    List<Object[]> findNewestTradeDateBefore(@Param("stockIds") Collection<Integer> stockIds,
                                             @Param("before") LocalDate before);

    List<DailyPrice> findByTradeDateInAndStockIdIn(Collection<LocalDate> tradeDates, Collection<Integer> stockIds);
}
