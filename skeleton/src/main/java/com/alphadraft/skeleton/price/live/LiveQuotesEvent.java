package com.alphadraft.skeleton.price.live;

import java.time.Instant;
import java.util.List;

// A "quotes" event on /prices/live/stream: only the stream's tickers that changed since its last
// push, at most one event per push interval (a second by default).
public record LiveQuotesEvent(Instant asOf, MarketSession session, List<LiveQuote> quotes) {
}
