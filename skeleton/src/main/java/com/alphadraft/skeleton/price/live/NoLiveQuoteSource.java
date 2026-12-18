package com.alphadraft.skeleton.price.live;

import java.util.List;

// The default when no FINNHUB_API_KEY is set (or app.live.enabled=false): no feed at all, so every
// quote is the last stored close with live=false and the browser labels prices as delayed.
public class NoLiveQuoteSource implements LiveQuoteSource {

    public static final String NAME = "none";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean isConnected() {
        return false;
    }

    @Override
    public int maxSymbols() {
        return 0;
    }

    @Override
    public void start(LiveTradeListener listener) {
    }

    @Override
    public void subscribe(List<String> tickers) {
    }

    @Override
    public void close() {
    }
}
