package com.alphadraft.skeleton.price;

import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.repository.StockRepository;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// Stores each stock's closing price once per trading day. PriceRefreshService decides when it runs
// (weekdays after the 4 PM New York close, or when an admin asks). Twelve Data's free tier allows 8
// calls a minute, so the job pauses between calls; a full run over the S&P 500 takes about an hour.
//
// Runs are idempotent: a stock that already has today's close is skipped without calling the API,
// so a second run on the same evening costs no API calls. A run on a holiday or weekend finds the
// previous trading day's close, which is already stored, so it adds nothing.
//
// Before the 4 PM close, Twelve Data's /quote answers with today's date and the intraday price.
// That price is not a close, so it is never stored: otherwise the evening run would find "today"
// already filled in and keep the intraday price as the close.
@Component
public class EndOfDayPriceJob {

    private static final Logger log = LoggerFactory.getLogger(EndOfDayPriceJob.class);
    private static final ZoneId MARKET_ZONE = ZoneId.of("America/New_York");
    private static final LocalTime MARKET_CLOSE = LocalTime.of(16, 0);

    private final StockRepository stocks;
    private final DailyPriceRepository prices;
    private final ClosingPriceProvider provider;
    private final long requestDelayMillis;
    private final Clock clock;

    public EndOfDayPriceJob(StockRepository stocks,
                            DailyPriceRepository prices,
                            ClosingPriceProvider provider,
                            long requestDelayMillis) {
        this(stocks, prices, provider, requestDelayMillis, Clock.systemUTC());
    }

    @Autowired
    public EndOfDayPriceJob(StockRepository stocks,
                            DailyPriceRepository prices,
                            ClosingPriceProvider provider,
                            @Value("${app.prices.request-delay-ms:8000}") long requestDelayMillis,
                            Clock clock) {
        this.stocks = stocks;
        this.prices = prices;
        this.provider = provider;
        this.requestDelayMillis = requestDelayMillis;
        this.clock = clock;
    }

    // Returns how many new closing prices were stored.
    public int recordClosingPrices() {
        if (!provider.isConfigured()) {
            log.warn("TWELVE_DATA_API_KEY is not set; skipping the end-of-day price update.");
            return 0;
        }
        int stored = 0;
        int failed = 0;
        for (Stock stock : stocks.findAll()) {
            try {
                if (recordOne(stock)) {
                    stored++;
                }
            } catch (RuntimeException e) {
                // One bad ticker or a network blip must not stop the other stocks.
                failed++;
                log.warn("Could not record the closing price for {}: {}", stock.getTicker(), e.getMessage());
            }
        }
        if (failed > 0) {
            log.warn("End-of-day price update: {} stock(s) failed and can be retried by the next run", failed);
        }
        return stored;
    }

    private boolean recordOne(Stock stock) {
        ZonedDateTime now = ZonedDateTime.now(clock).withZoneSameInstant(MARKET_ZONE);
        LocalDate today = now.toLocalDate();
        if (prices.exists(stock.getId(), today)) {
            return false;
        }
        Optional<ClosingPrice> latest;
        try {
            latest = provider.latestClose(stock.getTicker());
        } finally {
            pause();
        }
        if (latest.isEmpty()) {
            log.debug("No closing price available for {}", stock.getTicker());
            return false;
        }
        ClosingPrice close = latest.get();
        if (close.tradeDate().equals(today) && now.toLocalTime().isBefore(MARKET_CLOSE)) {
            log.debug("Skipping {}: the market has not closed yet, so {} is an intraday price",
                    stock.getTicker(), close.price());
            return false;
        }
        if (prices.exists(stock.getId(), close.tradeDate())) {
            return false;
        }
        prices.save(new DailyPrice(stock.getId(), close.tradeDate(),
                close.price().setScale(4, RoundingMode.HALF_UP), close.source()));
        return true;
    }

    private void pause() {
        if (requestDelayMillis <= 0) {
            return;
        }
        try {
            Thread.sleep(requestDelayMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
