package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.testsupport.FakeStockRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.Test;

class LiveCloseBookTest {

    private final FakeStockRepository stocks = new FakeStockRepository();
    private final List<DailyPrice> latest = new ArrayList<>();
    private final DailyPriceRepository prices = new DailyPriceRepository() {
        @Override
        public boolean exists(int stockId, LocalDate tradeDate) {
            return false;
        }

        @Override
        public DailyPrice save(DailyPrice price) {
            latest.add(price);
            return price;
        }

        @Override
        public List<DailyPrice> findLatestForEachStock() {
            return List.copyOf(latest);
        }
    };

    private static final LiveCloseQueries NO_PREVIOUS_CLOSES = new LiveCloseQueries() {
        @Override
        public List<DailyPrice> findCloseBeforeLatestForEachStock() {
            return List.of();
        }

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

    // A fresh database: the book is first read before the stock pool is seeded (dev mode's demo
    // data, or a first deploy). Once the stocks exist, the next lookup must find them instead of
    // waiting minutes for the scheduled reload.
    @Test
    void anEmptyPoolIsLookedUpAgainOnceTheStocksExist() {
        LiveCloseBook book = new LiveCloseBook(stocks, prices, NO_PREVIOUS_CLOSES, 0L);
        assertTrue(book.latestClose("AAPL").isEmpty());

        Stock apple = stocks.save(new Stock(0, "AAPL", "Apple Inc.", "Information Technology"));
        prices.save(new DailyPrice(apple.getId(), LocalDate.parse("2026-12-17"), new BigDecimal("233.0000"), "dev"));

        assertEquals(new BigDecimal("233.0000"), book.latestClose("AAPL").orElseThrow());
        assertTrue(book.isInPool("AAPL"));
        assertFalse(book.isInPool("TYPO"));
    }

    // Until the pool has loaded, no real stock may be called unknown (that page would get no live
    // prices until its stream reconnects); afterwards typos are told apart again.
    @Test
    void beforeThePoolLoadsEveryTickerGetsTheBenefitOfTheDoubt() {
        LiveCloseBook book = new LiveCloseBook(stocks, prices, NO_PREVIOUS_CLOSES, Long.MAX_VALUE);
        assertTrue(book.isInPool("AAPL"));
        assertTrue(book.isInPool("TYPO"));

        stocks.save(new Stock(0, "AAPL", "Apple Inc.", "Information Technology"));
        book.reload();
        assertTrue(book.isInPool("AAPL"));
        assertFalse(book.isInPool("TYPO"));
    }

    @Test
    void aLoadedPoolIsNotQueriedAgainOnEveryLookup() {
        stocks.save(new Stock(0, "AAPL", "Apple Inc.", "Information Technology"));
        LiveCloseBook book = new LiveCloseBook(stocks, prices, NO_PREVIOUS_CLOSES, 0L);
        assertTrue(book.isInPool("AAPL"));

        stocks.save(new Stock(0, "MSFT", "Microsoft", "Information Technology"));
        // Picked up by the scheduled reload or a price refresh, not by a lookup.
        assertFalse(book.isInPool("MSFT"));
        book.reload();
        assertTrue(book.isInPool("MSFT"));
    }
}
