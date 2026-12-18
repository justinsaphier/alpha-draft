package com.alphadraft.skeleton.research;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

// The last headlines fetched for a stock, as JSON, so opening a card again (or restarting the server)
// does not ask the news source again.
@Entity
@Table(name = "stock_news")
public class StockNews {

    @Id
    private String ticker;

    @Column(nullable = false)
    private Instant fetchedAt;

    // Plain text rather than @Lob, which PostgreSQL would store as a separate large object.
    @Column(nullable = false, columnDefinition = "text")
    private String itemsJson;

    protected StockNews() {
    }

    public StockNews(String ticker, Instant fetchedAt, String itemsJson) {
        this.ticker = ticker;
        this.fetchedAt = fetchedAt;
        this.itemsJson = itemsJson;
    }

    public String getTicker() { return ticker; }
    public Instant getFetchedAt() { return fetchedAt; }
    public String getItemsJson() { return itemsJson; }
}
