package com.alphadraft.skeleton.price.live;

import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.testsupport.FakeStockRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// Builds a LiveCloseBook over in-memory stocks and closes, for unit tests without a database.
final class StoredCloses {

    private final List<Stock> stocks = new ArrayList<>();
    private final List<DailyPrice> closes = new ArrayList<>();
    private final Map<String, Integer> ids = new HashMap<>();
    boolean failing;

    StoredCloses stock(String ticker) {
        ids.computeIfAbsent(ticker, t -> {
            int id = stocks.size() + 1;
            stocks.add(new Stock(id, t, t + " Inc.", "Information Technology"));
            return id;
        });
        return this;
    }

    StoredCloses close(String ticker, String day, String price) {
        stock(ticker);
        closes.add(new DailyPrice(ids.get(ticker), LocalDate.parse(day), new BigDecimal(price), "twelvedata"));
        return this;
    }

    LiveCloseBook book() {
        DailyPriceRepository prices = new DailyPriceRepository() {
            @Override
            public boolean exists(int stockId, LocalDate tradeDate) {
                return closes.stream().anyMatch(p -> p.getStockId() == stockId && p.getTradeDate().equals(tradeDate));
            }

            @Override
            public DailyPrice save(DailyPrice price) {
                closes.add(price);
                return price;
            }

            @Override
            public List<DailyPrice> findLatestForEachStock() {
                if (failing) {
                    throw new IllegalStateException("database asleep");
                }
                return ids.values().stream().map(id -> nth(id, 0)).flatMap(Optional::stream).toList();
            }
        };
        LiveCloseQueries queries = new LiveCloseQueries() {
            @Override
            public List<DailyPrice> findCloseBeforeLatestForEachStock() {
                return ids.values().stream().map(id -> nth(id, 1)).flatMap(Optional::stream).toList();
            }

            // The database queries behind the method above; LiveCloseQueriesTest runs them on H2.
            @Override
            public List<Object[]> findNewestTradeDateOfEachStock() {
                throw new UnsupportedOperationException();
            }

            @Override
            public List<Object[]> findNewestTradeDateBefore(Collection<Integer> stockIds, LocalDate before) {
                throw new UnsupportedOperationException();
            }

            @Override
            public List<DailyPrice> findByTradeDateInAndStockIdIn(Collection<LocalDate> days, Collection<Integer> stockIds) {
                throw new UnsupportedOperationException();
            }
        };
        return new LiveCloseBook(new FakeStockRepository(stocks.toArray(new Stock[0])), prices, queries);
    }

    // The stock's n-th most recent close.
    private Optional<DailyPrice> nth(int stockId, int n) {
        return closes.stream().filter(p -> p.getStockId() == stockId)
                .sorted(Comparator.comparing(DailyPrice::getTradeDate).reversed())
                .skip(n).findFirst();
    }
}
