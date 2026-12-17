package com.alphadraft.skeleton.price.live;

// Maps our tickers to Finnhub symbols. Our pool writes share classes with a dot (BRK.B, BF.B, as in
// the S&P 500 list). Finnhub is believed to use the same dot form for US stocks, so by default the
// ticker is sent as is. This was NOT checked against the live API: if Finnhub turns out to want
// BRK-B, set app.live.finnhub.class-separator=- and no code needs to change. Trades are mapped back
// through the symbols that were actually subscribed, so either form round-trips.
public final class FinnhubSymbols {

    private final String separator;

    public FinnhubSymbols(String separator) {
        this.separator = separator == null || separator.isEmpty() ? "." : separator;
    }

    public String toFinnhub(String ticker) {
        return ".".equals(separator) ? ticker : ticker.replace(".", separator);
    }
}
