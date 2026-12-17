package com.alphadraft.skeleton.price.live;

import com.alphadraft.skeleton.price.live.LiveCloseBook.Closes;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

// The latest price of every watched ticker, in memory only: live trades are never written to the
// database (official scoring always uses the stored daily closes). A quote is the latest live trade
// if there is one newer than the last stored close, otherwise that close marked live=false.
//
// latest(...) is also meant for server-side use, e.g. scoring a live month without a query per tick.
@Service
public class LivePriceService {

    private record Trade(BigDecimal price, Instant at) {
    }

    static final Duration CLOSES_RELOAD = Duration.ofMinutes(5);

    private static final Logger log = LoggerFactory.getLogger(LivePriceService.class);

    private final LiveQuoteSource source;
    private final LiveCloseBook closes;
    private final LiveScheduler scheduler;
    private final Clock clock;
    private final Map<String, Trade> trades = new ConcurrentHashMap<>();
    // Tickers whose quote changed since the last push; LiveStreamRegistry drains it.
    private final Set<String> changed = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean started = new AtomicBoolean();

    public LivePriceService(LiveQuoteSource source, LiveCloseBook closes, LiveScheduler scheduler, Clock clock) {
        this.source = source;
        this.closes = closes;
        this.scheduler = scheduler;
        this.clock = clock;
    }

    // Starts the feed once the app is up, after the closes are loaded so the first quotes (and the
    // dev simulation's starting levels) are measured against real data.
    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!started.compareAndSet(false, true)) {
            return;
        }
        closes.reload();
        scheduler.scheduleWithFixedDelay(closes::reload, CLOSES_RELOAD, CLOSES_RELOAD);
        source.start(this::onTrade);
        log.info("Live prices from source '{}'", source.name());
    }

    // From the source's thread. Prices get 4 decimals like stored closes. A trade older than the one
    // already held (they can arrive out of order) is ignored.
    void onTrade(String ticker, BigDecimal price, Instant at) {
        if (ticker == null || price == null || at == null || price.signum() <= 0) {
            return;
        }
        Trade next = new Trade(LiveQuote.scale(price), at);
        boolean[] updated = {false};
        trades.compute(ticker, (key, old) -> {
            if (old != null && at.isBefore(old.at())) {
                return old;
            }
            updated[0] = !next.equals(old);
            return next;
        });
        if (updated[0]) {
            changed.add(ticker);
        }
    }

    public Optional<LiveQuote> latest(String ticker) {
        Trade trade = trades.get(ticker);
        Closes close = closes.closes(ticker).orElse(null);
        if (trade != null && (close == null || trade.at().isAfter(close.latestAt()))) {
            LocalDate day = trade.at().atZone(MarketSession.NEW_YORK).toLocalDate();
            BigDecimal prevClose = close == null ? null : close.before(day);
            return Optional.of(LiveQuote.of(ticker, trade.price(), prevClose, trade.at(), true));
        }
        if (close == null) {
            return Optional.empty();
        }
        return Optional.of(LiveQuote.of(ticker, close.latest(), close.previous(), close.latestAt(), false));
    }

    // The quotes that exist, in the order asked for. A ticker with no price at all is left out.
    public Map<String, LiveQuote> latest(Collection<String> tickers) {
        Map<String, LiveQuote> out = new LinkedHashMap<>();
        for (String ticker : tickers) {
            latest(ticker).ifPresent(quote -> out.put(ticker, quote));
        }
        return out;
    }

    public LiveStatus status() {
        Instant now = clock.instant();
        return new LiveStatus(now, MarketSession.at(now), source.name(), source.isConnected());
    }

    public LiveSnapshot snapshot(List<String> tickers, List<String> unknown) {
        LiveStatus status = status();
        return new LiveSnapshot(status.asOf(), status.session(), status.source(), status.connected(),
                List.copyOf(latest(tickers).values()), List.copyOf(unknown));
    }

    // The tickers whose quote changed since the last call.
    Set<String> drainChanged() {
        Set<String> out = new HashSet<>();
        for (String ticker : changed) {
            if (changed.remove(ticker)) {
                out.add(ticker);
            }
        }
        return out;
    }

    // Drops trades for tickers nobody watches any more: once unwatched their last trade goes stale,
    // so until the feed sends a new one the stored close is the honest answer.
    void forget(Collection<String> tickers) {
        for (String ticker : tickers) {
            trades.remove(ticker);
            changed.remove(ticker);
        }
    }
}
