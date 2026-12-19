package com.alphadraft.skeleton.price.live;

import com.alphadraft.skeleton.price.live.FinnhubMessage.Trade;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.DoubleSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Live trades from Finnhub's WebSocket (wss://ws.finnhub.io?token=KEY). One connection; a
// {"type":"subscribe","symbol":"AAPL"} per ticker (50 symbols on the free plan); trades come back
// as {"type":"trade","data":[{"s","p","t","v"}]}. Written from Finnhub's documented protocol and
// tested against a fake connection: it has never talked to the real service.
//
//  - Connects only once there is something to watch, and closes a minute after there is nothing.
//  - Reconnects after a failed connect, a close or an error, with exponential backoff and jitter.
//  - During regular hours, a minute without any message means the connection is dead: reconnect.
//  - Changes to the watch list are sent as subscribe/unsubscribe for the difference only.
//  - Malformed messages are dropped; error messages are logged, and a symbol-limit error shrinks
//    the budget so the lowest-priority tickers are given up.
//  - Watched tickers that are not streamed are refreshed through REST /quote, one call at a time,
//    at most app.live.rest-calls-per-minute a minute (Finnhub's free plan allows 60), and never
//    while the market is closed.
//
// All state lives on one scheduler thread, so it needs no locks; other threads only post tasks.
public class FinnhubLiveQuoteSource implements LiveQuoteSource {

    public static final String NAME = "finnhub";
    public static final String DEFAULT_WS_URL = "wss://ws.finnhub.io";
    public static final String DEFAULT_REST_URL = "https://finnhub.io/api/v1";

    static final Duration STALE_AFTER = Duration.ofSeconds(60);
    static final Duration WATCHDOG_EVERY = Duration.ofSeconds(10);
    static final Duration IDLE_CLOSE_AFTER = Duration.ofSeconds(60);
    // A connection that lasted this long counts as healthy: the next reconnect starts from scratch.
    static final Duration STABLE_AFTER = Duration.ofSeconds(60);
    static final Duration RATE_LIMIT_PAUSE = Duration.ofSeconds(60);
    static final Backoff RECONNECT = new Backoff(Duration.ofSeconds(1), Duration.ofSeconds(60));

    private static final Logger log = LoggerFactory.getLogger(FinnhubLiveQuoteSource.class);

    private final FinnhubConnection.Connector connector;
    private final FinnhubQuoteClient rest;
    private final LiveScheduler scheduler;
    private final AutoCloseable schedulerOwner;
    private final Clock clock;
    private final DoubleSupplier random;
    private final FinnhubSymbols symbols;
    private final Duration restInterval;
    private final FinnhubMessageParser parser = new FinnhubMessageParser();

    private volatile int budget;
    private volatile boolean connected;
    private volatile boolean closed;

    // Only touched on the scheduler thread.
    private LiveTradeListener listener;
    private boolean started;
    private List<String> wanted = List.of();
    private List<String> screens = List.of();
    private final Map<String, String> subscribed = new LinkedHashMap<>(); // Finnhub symbol -> our ticker
    private FinnhubConnection connection;
    private boolean connecting;
    private long generation;
    // A connection can end before the task that records it has run; this remembers that it did.
    private long endedEarly = -1;
    private int attempt;
    private int failuresInRow;
    private Instant openedAt;
    private Instant lastMessageAt;
    private LiveScheduler.Task reconnect;
    private LiveScheduler.Task idleClose;
    private final List<LiveScheduler.Task> loops = new ArrayList<>();
    private int nextTopUp;
    private boolean restBusy;
    private Instant restPausedUntil = Instant.MIN;

    // rest may be null (no REST top-up). schedulerOwner, if given, is closed with the source.
    FinnhubLiveQuoteSource(FinnhubConnection.Connector connector, FinnhubQuoteClient rest, LiveScheduler scheduler,
                           AutoCloseable schedulerOwner, Clock clock, DoubleSupplier random, FinnhubSymbols symbols,
                           int maxSymbols, Duration restInterval) {
        this.connector = connector;
        this.rest = rest;
        this.scheduler = scheduler;
        this.schedulerOwner = schedulerOwner;
        this.clock = clock;
        this.random = random;
        this.symbols = symbols;
        this.budget = Math.max(0, maxSymbols);
        this.restInterval = restInterval;
    }

    public static FinnhubLiveQuoteSource create(String apiKey, String wsUrl, String restUrl, String classSeparator,
                                                int maxSymbols, int restCallsPerMinute, Clock clock) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        ExecutorLiveScheduler scheduler = new ExecutorLiveScheduler("live-finnhub", 1);
        FinnhubQuoteClient rest = restCallsPerMinute > 0 ? new FinnhubQuoteClient(http, restUrl, apiKey) : null;
        Duration interval = Duration.ofMillis(60_000L / Math.max(1, restCallsPerMinute));
        return new FinnhubLiveQuoteSource(new JdkFinnhubConnector(http, wsUrl, apiKey), rest, scheduler, scheduler,
                clock, Math::random, new FinnhubSymbols(classSeparator), maxSymbols, interval);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean isConnected() {
        return connected;
    }

    @Override
    public int maxSymbols() {
        return budget;
    }

    @Override
    public void start(LiveTradeListener tradeListener) {
        scheduler.execute(() -> {
            if (started || closed) {
                return;
            }
            started = true;
            listener = tradeListener;
            loops.add(scheduler.scheduleWithFixedDelay(this::checkStale, WATCHDOG_EVERY, WATCHDOG_EVERY));
            if (rest != null) {
                loops.add(scheduler.scheduleWithFixedDelay(this::topUpOne, restInterval, restInterval));
            }
            apply();
        });
    }

    @Override
    public void subscribe(List<String> tickers) {
        List<String> copy = List.copyOf(tickers);
        scheduler.execute(() -> {
            wanted = copy;
            apply();
        });
    }

    @Override
    public void onScreens(List<String> tickers) {
        List<String> copy = List.copyOf(tickers);
        scheduler.execute(() -> screens = copy);
    }

    @Override
    public void close() {
        closed = true;
        connected = false;
        scheduler.execute(() -> {
            loops.forEach(LiveScheduler.Task::cancel);
            cancel(reconnect);
            cancel(idleClose);
            drop();
        });
        if (schedulerOwner != null) {
            // Let the clean-up above run, then stop the thread.
            scheduler.schedule(() -> closeQuietly(schedulerOwner), Duration.ofMillis(100));
        }
    }

    // ---- Connection life cycle (scheduler thread) ----

    private List<String> target() {
        int limit = Math.min(budget, wanted.size());
        return limit == wanted.size() ? wanted : wanted.subList(0, limit);
    }

    // Brings the connection in line with the watch list.
    private void apply() {
        if (!started || closed) {
            return;
        }
        List<String> target = target();
        if (connection != null) {
            sendDiff(target);
        }
        if (target.isEmpty()) {
            cancel(reconnect);
            reconnect = null;
            if (connection != null || connecting) {
                scheduleIdleClose();
            }
            return;
        }
        cancel(idleClose);
        idleClose = null;
        if (connection == null && !connecting && reconnect == null) {
            connect();
        }
    }

    private void connect() {
        connecting = true;
        long gen = ++generation;
        CompletableFuture<FinnhubConnection> future;
        try {
            future = connector.connect(handler(gen));
        } catch (RuntimeException e) {
            future = CompletableFuture.failedFuture(e);
        }
        future.whenComplete((opened, error) -> scheduler.execute(() -> opened(gen, opened, error)));
    }

    private FinnhubConnection.Handler handler(long gen) {
        return new FinnhubConnection.Handler() {
            @Override
            public void onText(String message) {
                scheduler.execute(() -> received(gen, message));
            }

            @Override
            public void onClosed(String reason) {
                scheduler.execute(() -> lost(gen, reason));
            }
        };
    }

    private void opened(long gen, FinnhubConnection opened, Throwable error) {
        if (gen != generation || closed) {
            if (opened != null) {
                opened.close();
            }
            return;
        }
        connecting = false;
        if (error == null && endedEarly == gen) {
            opened.close();
            error = new IllegalStateException("closed right after it opened");
        }
        if (error != null) {
            failuresInRow++;
            String reason = describe(error);
            if (failuresInRow == 1 || failuresInRow % 10 == 0) {
                log.warn("Could not connect to Finnhub for live prices ({} in a row): {}", failuresInRow, reason);
            } else {
                log.debug("Could not connect to Finnhub: {}", reason);
            }
            scheduleReconnect();
            return;
        }
        log.info("Connected to Finnhub for live prices ({} tickers)", target().size());
        failuresInRow = 0;
        connection = opened;
        openedAt = clock.instant();
        lastMessageAt = openedAt;
        subscribed.clear();
        connected = true;
        List<String> target = target();
        sendDiff(target);
        if (target.isEmpty()) {
            scheduleIdleClose();
        }
    }

    private void lost(long gen, String reason) {
        if (gen != generation) {
            return;
        }
        if (connection == null) {
            if (connecting) {
                endedEarly = gen;
            }
            return;
        }
        Instant now = clock.instant();
        boolean wasStable = openedAt != null && Duration.between(openedAt, now).compareTo(STABLE_AFTER) >= 0;
        drop();
        if (closed) {
            return;
        }
        if (wasStable) {
            attempt = 0;
        }
        log.warn("Finnhub live connection ended: {}", reason);
        if (!target().isEmpty()) {
            scheduleReconnect();
        }
    }

    // Forgets the current connection (closing it if it is still open). Events from it are ignored.
    private void drop() {
        FinnhubConnection old = connection;
        generation++;
        connection = null;
        connecting = false;
        connected = false;
        subscribed.clear();
        if (old != null) {
            old.close();
        }
    }

    private void scheduleReconnect() {
        if (reconnect != null || closed) {
            return;
        }
        Duration delay = RECONNECT.delay(attempt, random.getAsDouble());
        attempt = Math.min(attempt + 1, 30);
        reconnect = scheduler.schedule(() -> {
            reconnect = null;
            if (!closed && connection == null && !connecting && !target().isEmpty()) {
                connect();
            }
        }, delay);
    }

    private void scheduleIdleClose() {
        if (idleClose != null) {
            return;
        }
        idleClose = scheduler.schedule(() -> {
            idleClose = null;
            if (!closed && target().isEmpty() && connection != null) {
                log.info("Closing the Finnhub live connection: nothing to watch");
                drop();
            }
        }, IDLE_CLOSE_AFTER);
    }

    // Runs every few seconds: a silent connection during regular hours is presumed dead.
    private void checkStale() {
        if (closed || connection == null || subscribed.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        if (MarketSession.at(now) != MarketSession.REGULAR) {
            return;
        }
        Duration silent = Duration.between(lastMessageAt, now);
        if (silent.compareTo(STALE_AFTER) > 0) {
            log.warn("No message from Finnhub for {} s during market hours; reconnecting", silent.toSeconds());
            drop();
            scheduleReconnect();
        }
    }

    // ---- Messages (scheduler thread) ----

    private void received(long gen, String text) {
        if (gen != generation || connection == null || closed) {
            return;
        }
        lastMessageAt = clock.instant();
        FinnhubMessage message = parser.parse(text);
        if (message instanceof FinnhubMessage.Trades trades) {
            deliver(trades.trades());
        } else if (message instanceof FinnhubMessage.Error error) {
            onError(error);
        } else if (message instanceof FinnhubMessage.Malformed malformed) {
            log.debug("Dropped a malformed Finnhub message: {}", malformed.reason());
        }
        // A ping, or a type this client does not use, only shows the connection is alive.
    }

    // One message can hold many trades; only the latest per symbol matters.
    private void deliver(List<Trade> trades) {
        Map<String, Trade> latest = new LinkedHashMap<>();
        for (Trade trade : trades) {
            Trade seen = latest.get(trade.symbol());
            if (seen == null || !trade.at().isBefore(seen.at())) {
                latest.put(trade.symbol(), trade);
            }
        }
        for (Trade trade : latest.values()) {
            String ticker = subscribed.get(trade.symbol());
            if (ticker != null) {
                listener.onTrade(ticker, trade.price(), trade.at());
            }
        }
    }

    private void onError(FinnhubMessage.Error error) {
        log.warn("Finnhub reported an error: {}", error.message());
        if (error.isSymbolLimit() && !subscribed.isEmpty()) {
            int reduced = Math.max(1, subscribed.size() * 4 / 5);
            if (reduced < budget) {
                budget = reduced;
                log.warn("Finnhub refused more symbols; streaming at most {} from now on", reduced);
                sendDiff(target());
            }
        }
    }

    private void sendDiff(List<String> target) {
        if (connection == null) {
            return;
        }
        Map<String, String> want = new LinkedHashMap<>();
        for (String ticker : target) {
            want.put(symbols.toFinnhub(ticker), ticker);
        }
        SubscriptionPlanner.Diff diff = SubscriptionPlanner.Diff.between(subscribed.keySet(), want.keySet());
        for (String symbol : diff.unsubscribe()) {
            connection.send(FinnhubMessageParser.subscription(false, symbol));
            subscribed.remove(symbol);
        }
        for (String symbol : diff.subscribe()) {
            connection.send(FinnhubMessageParser.subscription(true, symbol));
            subscribed.put(symbol, want.get(symbol));
        }
    }

    // ---- REST top-up (scheduler thread) ----

    private void topUpOne() {
        if (closed || rest == null || restBusy || screens.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        if (now.isBefore(restPausedUntil) || MarketSession.at(now) == MarketSession.CLOSED) {
            return;
        }
        Set<String> streaming = connection == null ? Set.of() : new HashSet<>(subscribed.values());
        List<String> due = screens.stream().filter(t -> !streaming.contains(t)).toList();
        if (due.isEmpty()) {
            return;
        }
        String ticker = due.get(nextTopUp++ % due.size());
        if (nextTopUp >= due.size()) {
            nextTopUp = 0;
        }
        restBusy = true;
        CompletableFuture<java.util.Optional<FinnhubMessageParser.RestQuote>> call;
        try {
            call = rest.quote(symbols.toFinnhub(ticker));
        } catch (RuntimeException e) {
            call = CompletableFuture.failedFuture(e);
        }
        call.whenComplete((quote, error) -> scheduler.execute(() -> {
            restBusy = false;
            if (closed) {
                return;
            }
            if (error != null) {
                Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
                if (cause instanceof FinnhubQuoteClient.RateLimitedException) {
                    restPausedUntil = clock.instant().plus(RATE_LIMIT_PAUSE);
                    log.warn("Finnhub REST rate limit reached; pausing quote refreshes for a minute");
                } else {
                    log.debug("Finnhub quote for {} failed: {}", ticker, cause.getClass().getSimpleName());
                }
                return;
            }
            if (screens.contains(ticker)) {
                quote.ifPresent(q -> listener.onTrade(ticker, q.price(), q.at()));
            }
        }));
    }

    // ---- Helpers ----

    private static String describe(Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }

    private static void cancel(LiveScheduler.Task task) {
        if (task != null) {
            task.cancel();
        }
    }

    private static void closeQuietly(AutoCloseable closeable) {
        try {
            closeable.close();
        } catch (Exception e) {
            log.debug("Closing the Finnhub scheduler failed: {}", e.toString());
        }
    }
}
