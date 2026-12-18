package com.alphadraft.skeleton.price.live;

import java.time.Instant;
import java.util.List;

// GET /prices/live, and the first "snapshot" event of /prices/live/stream: every requested ticker
// that has a price, live or the last stored close. unknown lists requested tickers that are not in
// the stock pool; they get no quote.
public record LiveSnapshot(Instant asOf, MarketSession session, String source, boolean connected,
                           List<LiveQuote> quotes, List<String> unknown) {
}
