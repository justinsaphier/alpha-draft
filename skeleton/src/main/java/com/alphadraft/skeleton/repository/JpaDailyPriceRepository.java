package com.alphadraft.skeleton.repository;

import com.alphadraft.skeleton.model.DailyPrice;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

// DailyPriceRepository backed by Supabase PostgreSQL through Spring Data JPA.
public class JpaDailyPriceRepository implements DailyPriceRepository {

    private final DailyPriceJpaRepository jpa;

    public JpaDailyPriceRepository(DailyPriceJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public boolean exists(int stockId, LocalDate tradeDate) {
        return jpa.existsByStockIdAndTradeDate(stockId, tradeDate);
    }

    @Override
    public DailyPrice save(DailyPrice price) {
        return jpa.save(price);
    }

    // Two short queries: each stock's newest date, then those rows. The single query this replaces
    // ran a subquery for every stored price, so it slowed down as the history grew (1.5 s at 100,000
    // prices on H2). The rows are read by day alone and matched here, because a list of every stock's id
    // in the query took the dev database half a second. Sorted by stock so the answer's order is stable.
    @Override
    public List<DailyPrice> findLatestForEachStock() {
        Map<Integer, LocalDate> newest = new HashMap<>();
        for (Object[] row : jpa.findNewestTradeDates()) {
            newest.put(((Number) row[0]).intValue(), (LocalDate) row[1]);
        }
        if (newest.isEmpty()) {
            return List.of();
        }
        List<DailyPrice> latest = new ArrayList<>();
        for (DailyPrice price : jpa.findByTradeDateIn(new HashSet<>(newest.values()))) {
            if (price.getTradeDate().equals(newest.get(price.getStockId()))) {
                latest.add(price);
            }
        }
        latest.sort(Comparator.comparingInt(DailyPrice::getStockId));
        return latest;
    }
}
