package com.alphadraft.skeleton.price.live;

import java.math.BigDecimal;
import java.time.Instant;

// Where a LiveQuoteSource reports trades. Called from the source's own thread.
@FunctionalInterface
public interface LiveTradeListener {

    void onTrade(String ticker, BigDecimal price, Instant at);
}
