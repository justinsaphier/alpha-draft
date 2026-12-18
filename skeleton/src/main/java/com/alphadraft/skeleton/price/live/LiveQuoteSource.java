package com.alphadraft.skeleton.price.live;

import java.util.List;

// Where live trade prices come from. LivePriceConfig picks one:
//   FinnhubLiveQuoteSource    FINNHUB_API_KEY is set (never in the dev profile)
//   SimulatedLiveQuoteSource  the dev profile only; a random walk around the stored closes
//   NoLiveQuoteSource         otherwise; nothing is live and pages show the last close
// LivePriceService starts the source once; LiveSubscriptionManager tells it what to watch.
// Live trades are only ever kept in memory, never written to the database.
public interface LiveQuoteSource extends AutoCloseable {

    // "finnhub", "simulated" or "none". Sent to the browser so it can label the prices.
    String name();

    // True while the feed is connected and can deliver trades.
    boolean isConnected();

    // How many tickers the source can stream at once (Finnhub's free plan: 50).
    int maxSymbols();

    void start(LiveTradeListener listener);

    // The tickers to stream, already capped to maxSymbols() and in priority order. Called with the
    // whole set every time; the source works out what to subscribe and unsubscribe.
    void subscribe(List<String> tickers);

    // Every ticker open on someone's screen, most-watched first. A source with a slower per-ticker
    // API refreshes the ones it is not streaming, within its rate budget; others ignore this.
    default void onScreens(List<String> tickers) {
    }

    // Stops for good: closes connections and threads. Spring calls it when the app shuts down.
    @Override
    void close();
}
