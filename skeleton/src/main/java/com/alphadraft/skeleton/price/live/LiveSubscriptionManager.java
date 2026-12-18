package com.alphadraft.skeleton.price.live;

import com.alphadraft.skeleton.league.DraftPick;
import com.alphadraft.skeleton.league.DraftPickRepository;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueRepository;
import com.alphadraft.skeleton.league.LeagueStatus;
import com.alphadraft.skeleton.price.live.SubscriptionPlanner.Plan;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// Keeps the live feed's symbol budget spent on what matters (see SubscriptionPlanner for the
// order): drafted stocks in active leagues, then tickers open on players' screens. Screens are the
// open streams plus recent polls (a polling page counts for POLL_INTEREST after its last request).
// The plan is recomputed when a stream opens or closes, when a poll asks for something new, every
// few seconds, and after the drafted stocks are re-read (every minute, to pick up new draft picks).
@Component
public class LiveSubscriptionManager {

    static final Duration POLL_INTEREST = Duration.ofSeconds(10);
    static final Duration RECOMPUTE_EVERY = Duration.ofSeconds(10);
    static final Duration DRAFTED_EVERY = Duration.ofMinutes(1);

    private record Poll(List<String> tickers, Instant expires) {
    }

    private static final Logger log = LoggerFactory.getLogger(LiveSubscriptionManager.class);

    private final LiveQuoteSource source;
    private final LivePriceService prices;
    private final LeagueRepository leagues;
    private final DraftPickRepository picks;
    private final LiveScheduler scheduler;
    private final Clock clock;
    private final int maxSymbols;
    private final AtomicBoolean started = new AtomicBoolean();

    private volatile Map<String, Integer> drafted = Map.of();
    // Guarded by this.
    private final Map<Long, List<String>> streams = new HashMap<>();
    private final Map<String, Poll> polls = new HashMap<>();
    private List<String> streaming = List.of();
    private List<String> screens = List.of();

    public LiveSubscriptionManager(LiveQuoteSource source, LivePriceService prices, LeagueRepository leagues,
                                   DraftPickRepository picks, LiveScheduler scheduler, Clock clock,
                                   @Value("${app.live.max-symbols:50}") int maxSymbols) {
        this.source = source;
        this.prices = prices;
        this.leagues = leagues;
        this.picks = picks;
        this.scheduler = scheduler;
        this.clock = clock;
        this.maxSymbols = maxSymbols;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!started.compareAndSet(false, true)) {
            return;
        }
        scheduler.scheduleWithFixedDelay(this::refreshDrafted, Duration.ZERO, DRAFTED_EVERY);
        scheduler.scheduleWithFixedDelay(this::recompute, RECOMPUTE_EVERY, RECOMPUTE_EVERY);
    }

    public synchronized void streamOpened(long id, List<String> tickers) {
        streams.put(id, List.copyOf(tickers));
        recompute();
    }

    public synchronized void streamClosed(long id) {
        if (streams.remove(id) != null) {
            recompute();
        }
    }

    // A snapshot request from a polling page. key identifies the page (user and client id).
    public synchronized void polled(String key, List<String> tickers) {
        Poll before = polls.put(key, new Poll(List.copyOf(tickers), clock.instant().plus(POLL_INTEREST)));
        if (before == null || !before.tickers().equals(tickers)) {
            recompute();
        }
    }

    // True if the ticker is drafted in a league that is drafting, in preseason or in season.
    public boolean isDrafted(String ticker) {
        return drafted.containsKey(ticker);
    }

    public synchronized List<String> streaming() {
        return streaming;
    }

    public synchronized void recompute() {
        Instant now = clock.instant();
        polls.values().removeIf(poll -> poll.expires().isBefore(now));
        Map<String, Integer> watchers = new HashMap<>();
        streams.values().forEach(list -> list.forEach(t -> watchers.merge(t, 1, Integer::sum)));
        polls.values().forEach(poll -> poll.tickers().forEach(t -> watchers.merge(t, 1, Integer::sum)));

        int cap = Math.min(maxSymbols, source.maxSymbols());
        Plan plan = SubscriptionPlanner.plan(drafted, watchers, streaming, cap);
        List<String> onScreens = watchers.keySet().stream()
                .sorted(Comparator.<String>comparingInt(t -> -watchers.get(t)).thenComparing(Comparator.naturalOrder()))
                .toList();

        Set<String> before = new LinkedHashSet<>(streaming);
        before.addAll(screens);
        if (!plan.stream().equals(streaming)) {
            source.subscribe(plan.stream());
        }
        if (!onScreens.equals(screens)) {
            source.onScreens(onScreens);
        }
        streaming = plan.stream();
        screens = onScreens;
        before.removeAll(streaming);
        before.removeAll(screens);
        if (!before.isEmpty()) {
            prices.forget(before);
        }
    }

    // Re-reads which stocks are drafted in active leagues: in season first, then preseason, then drafting.
    public void refreshDrafted() {
        Map<String, Integer> next = new HashMap<>();
        try {
            for (League league : leagues.findAll()) {
                Integer tier = tier(league.getStatus());
                if (tier == null) {
                    continue;
                }
                for (DraftPick pick : picks.findByLeagueIdOrderByOverallAsc(league.getId())) {
                    if (pick.getTicker() != null) {
                        next.merge(pick.getTicker().toUpperCase(Locale.ROOT), tier, Math::min);
                    }
                }
            }
        } catch (RuntimeException e) {
            log.warn("Could not read the drafted stocks for live prices: {}", e.getMessage());
            return;
        }
        drafted = Map.copyOf(next);
        recompute();
    }

    private static Integer tier(LeagueStatus status) {
        if (status == null) {
            return null;
        }
        switch (status) {
            case IN_SEASON:
                return SubscriptionPlanner.IN_SEASON;
            case PRESEASON:
                return SubscriptionPlanner.PRESEASON;
            case DRAFTING:
                return SubscriptionPlanner.DRAFTING;
            default:
                return null;
        }
    }
}
