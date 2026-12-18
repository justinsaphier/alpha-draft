package com.alphadraft.skeleton.research;

import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.StockJpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

// Finds the stock a URL names by its ticker, in any case ("brk.b"), or answers 404.
@Component
public class StockFinder {

    private final StockJpaRepository stocks;

    public StockFinder(StockJpaRepository stocks) {
        this.stocks = stocks;
    }

    public Stock byTicker(String ticker) {
        String wanted = ticker == null ? "" : ticker.trim();
        return stocks.findFirstByTickerIgnoreCase(wanted)
                .orElseThrow(() -> new ResearchException(HttpStatus.NOT_FOUND,
                        wanted.length() > 12 ? "That stock is not in the pool." : wanted + " is not in the stock pool."));
    }
}
