package com.alphadraft.skeleton.price.live;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

// One ticker's latest price, as sent to the browser.
//   live      true for a trade from the live feed; false for the last stored close (no feed, or
//             no trade since the app started watching the ticker).
//   prevClose the stored close before the price's trading day; change and changePct (in percent,
//             1.5 means +1.5%) are measured against it. All three are null when no earlier close
//             is stored.
//   at        when the trade happened, or 4 PM New York time on the close's trading day.
// Prices have 4 decimals, rounded half-up like the stored closes, so a page that scores live
// prices gets the same points the backend would if the month ended at that price.
public record LiveQuote(String ticker, BigDecimal price, BigDecimal prevClose, BigDecimal change,
                        BigDecimal changePct, Instant at, boolean live) {

    static final int PRICE_SCALE = 4;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    static LiveQuote of(String ticker, BigDecimal price, BigDecimal prevClose, Instant at, boolean live) {
        BigDecimal change = null;
        BigDecimal changePct = null;
        if (prevClose != null && prevClose.signum() > 0) {
            change = price.subtract(prevClose);
            changePct = change.multiply(HUNDRED).divide(prevClose, PRICE_SCALE, RoundingMode.HALF_UP);
        }
        return new LiveQuote(ticker, price, prevClose, change, changePct, at, live);
    }

    static BigDecimal scale(BigDecimal price) {
        return price.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
    }
}
