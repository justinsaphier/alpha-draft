package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.price.live.FinnhubMessageParser.RestQuote;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

// FinnhubLiveQuoteSource against a fake Finnhub: no network, time moved by hand.
class FinnhubLiveQuoteSourceTest {

    // Thursday 11:00 in New York: regular hours.
    private static final Instant MARKET_HOURS = newYork("2026-12-17T11:00");
    private static final Instant NIGHT = newYork("2026-12-17T22:00");

    private static Instant newYork(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(MarketSession.NEW_YORK).toInstant();
    }

    private record Received(String ticker, BigDecimal price, Instant at) {
    }

    // Connection attempts wait until the test accepts or refuses them.
    private static final class FakeFinnhub implements FinnhubConnection.Connector {
        private final List<CompletableFuture<FinnhubConnection>> waiting = new ArrayList<>();
        private final List<FinnhubConnection.Handler> handlers = new ArrayList<>();
        int attempts;

        @Override
        public CompletableFuture<FinnhubConnection> connect(FinnhubConnection.Handler handler) {
            attempts++;
            CompletableFuture<FinnhubConnection> future = new CompletableFuture<>();
            waiting.add(future);
            handlers.add(handler);
            return future;
        }

        FakeConnection accept() {
            FakeConnection connection = new FakeConnection(handlers.remove(0));
            waiting.remove(0).complete(connection);
            return connection;
        }

        FakeConnection acceptAfterItCloses() {
            FakeConnection connection = new FakeConnection(handlers.remove(0));
            connection.drop();
            waiting.remove(0).complete(connection);
            return connection;
        }

        void refuse() {
            handlers.remove(0);
            waiting.remove(0).completeExceptionally(new IOException("handshake refused with HTTP 401"));
        }

        boolean hasWaiting() {
            return !waiting.isEmpty();
        }
    }

    private static final class FakeConnection implements FinnhubConnection {
        private final FinnhubConnection.Handler handler;
        final List<String> sent = new ArrayList<>();
        boolean closed;

        FakeConnection(FinnhubConnection.Handler handler) {
            this.handler = handler;
        }

        @Override
        public void send(String text) {
            sent.add(text);
        }

        @Override
        public void close() {
            closed = true;
        }

        void receive(String message) {
            handler.onText(message);
        }

        void drop() {
            handler.onClosed("closed by Finnhub (1006)");
        }
    }

    // REST quotes answered from a list the test fills in; records what was asked.
    private static final class FakeRest extends FinnhubQuoteClient {
        final List<String> asked = new ArrayList<>();
        RuntimeException failure;

        FakeRest() {
            super(HttpClient.newHttpClient(), "http://127.0.0.1:9", "test-key");
        }

        @Override
        public CompletableFuture<Optional<RestQuote>> quote(String symbol) {
            asked.add(symbol);
            if (failure != null) {
                return CompletableFuture.failedFuture(failure);
            }
            return CompletableFuture.completedFuture(Optional.of(
                    new RestQuote(new BigDecimal("100.50"), Instant.ofEpochSecond(1765990800L))));
        }
    }

    private final MutableClock clock = new MutableClock(MARKET_HOURS);
    private final ManualScheduler scheduler = new ManualScheduler(clock);
    private final FakeFinnhub finnhub = new FakeFinnhub();
    private final FakeRest rest = new FakeRest();
    private final List<Received> trades = new ArrayList<>();

    private FinnhubLiveQuoteSource source(int maxSymbols, String separator) {
        // random 0: every reconnect waits exactly half of its backoff ceiling.
        FinnhubLiveQuoteSource source = new FinnhubLiveQuoteSource(finnhub, rest, scheduler, null, clock, () -> 0.0,
                new FinnhubSymbols(separator), maxSymbols, Duration.ofMillis(1200));
        source.start((ticker, price, at) -> trades.add(new Received(ticker, price, at)));
        scheduler.runDue();
        return source;
    }

    private FakeConnection connected(FinnhubLiveQuoteSource source, List<String> tickers) {
        source.subscribe(tickers);
        scheduler.runDue();
        FakeConnection connection = finnhub.accept();
        scheduler.runDue();
        return connection;
    }

    private static String sub(String symbol) {
        return FinnhubMessageParser.subscription(true, symbol);
    }

    private static String unsub(String symbol) {
        return FinnhubMessageParser.subscription(false, symbol);
    }

    @Test
    void connectsOnlyOnceThereIsSomethingToWatchAndSubscribesEachTicker() {
        FinnhubLiveQuoteSource source = source(50, ".");
        scheduler.advance(Duration.ofMinutes(5));
        assertEquals(0, finnhub.attempts);
        assertFalse(source.isConnected());

        FakeConnection connection = connected(source, List.of("AAPL", "MSFT"));

        assertEquals(1, finnhub.attempts);
        assertTrue(source.isConnected());
        assertEquals(List.of(sub("AAPL"), sub("MSFT")), connection.sent);
    }

    @Test
    void sendsOnlyTheDifferenceWhenTheWatchListChanges() {
        FinnhubLiveQuoteSource source = source(50, ".");
        FakeConnection connection = connected(source, List.of("AAPL", "MSFT"));
        connection.sent.clear();

        source.subscribe(List.of("MSFT", "NVDA"));
        scheduler.runDue();

        assertEquals(List.of(unsub("AAPL"), sub("NVDA")), connection.sent);
        assertEquals(1, finnhub.attempts);
    }

    @Test
    void onlyTheBudgetIsSubscribed() {
        FinnhubLiveQuoteSource source = source(2, ".");
        FakeConnection connection = connected(source, List.of("AAPL", "MSFT", "NVDA"));

        assertEquals(List.of(sub("AAPL"), sub("MSFT")), connection.sent);
        assertEquals(2, source.maxSymbols());
    }

    @Test
    void deliversTheLatestTradePerSymbolMappedBackToOurTickers() {
        FinnhubLiveQuoteSource source = source(50, "-");
        FakeConnection connection = connected(source, List.of("AAPL", "BRK.B"));
        assertEquals(List.of(sub("AAPL"), sub("BRK-B")), connection.sent);

        connection.receive("{\"type\":\"trade\",\"data\":["
                + "{\"s\":\"AAPL\",\"p\":234.11,\"t\":1765990800000,\"v\":10},"
                + "{\"s\":\"BRK-B\",\"p\":512.25,\"t\":1765990800100,\"v\":1},"
                + "{\"s\":\"AAPL\",\"p\":234.33,\"t\":1765990800500,\"v\":10},"
                + "{\"s\":\"AAPL\",\"p\":234.22,\"t\":1765990800200,\"v\":10},"
                + "{\"s\":\"TSLA\",\"p\":250.00,\"t\":1765990800300,\"v\":10}]}");
        scheduler.runDue();

        assertEquals(List.of(
                new Received("AAPL", new BigDecimal("234.33"), Instant.ofEpochMilli(1765990800500L)),
                new Received("BRK.B", new BigDecimal("512.25"), Instant.ofEpochMilli(1765990800100L))), trades);
    }

    @Test
    void pingsErrorsAndMalformedMessagesDoNotBreakTheConnection() {
        FinnhubLiveQuoteSource source = source(50, ".");
        FakeConnection connection = connected(source, List.of("AAPL"));

        connection.receive("{\"type\":\"ping\"}");
        connection.receive("not json at all");
        connection.receive("{\"type\":\"trade\",\"data\":\"oops\"}");
        connection.receive("{\"type\":\"error\",\"msg\":\"Invalid symbol ZZZZ\"}");
        scheduler.runDue();

        assertTrue(source.isConnected());
        assertFalse(connection.closed);
        assertTrue(trades.isEmpty());
        assertEquals(1, finnhub.attempts);
    }

    @Test
    void reconnectsWithGrowingBackoffAndResubscribesEverything() {
        FinnhubLiveQuoteSource source = source(50, ".");
        FakeConnection first = connected(source, List.of("AAPL", "MSFT"));

        first.drop();
        scheduler.runDue();
        assertFalse(source.isConnected());

        // Attempt 0 waits 500 ms (half of 1 s with random 0).
        scheduler.advance(Duration.ofMillis(499));
        assertEquals(1, finnhub.attempts);
        scheduler.advance(Duration.ofMillis(1));
        assertEquals(2, finnhub.attempts);

        // That attempt fails: the next waits 1 s, then 2 s.
        finnhub.refuse();
        scheduler.runDue();
        scheduler.advance(Duration.ofMillis(999));
        assertEquals(2, finnhub.attempts);
        scheduler.advance(Duration.ofMillis(1));
        assertEquals(3, finnhub.attempts);
        finnhub.refuse();
        scheduler.runDue();
        scheduler.advance(Duration.ofMillis(1999));
        assertEquals(3, finnhub.attempts);
        scheduler.advance(Duration.ofMillis(1));
        assertEquals(4, finnhub.attempts);

        FakeConnection second = finnhub.accept();
        scheduler.runDue();
        assertTrue(source.isConnected());
        assertEquals(List.of(sub("AAPL"), sub("MSFT")), second.sent);
    }

    @Test
    void aConnectionThatLastedResetsTheBackoff() {
        FinnhubLiveQuoteSource source = source(50, ".");
        FakeConnection first = connected(source, List.of("AAPL"));
        first.drop();
        scheduler.runDue();
        scheduler.advance(Duration.ofMillis(500));
        finnhub.refuse();
        scheduler.runDue();
        scheduler.advance(Duration.ofSeconds(1));
        FakeConnection second = finnhub.accept();
        scheduler.runDue();

        // Healthy for over a minute (pings keep it from looking stale), then dropped: back to 500 ms.
        for (int i = 0; i < 7; i++) {
            scheduler.advance(Duration.ofSeconds(10));
            second.receive("{\"type\":\"ping\"}");
        }
        second.drop();
        scheduler.runDue();
        int before = finnhub.attempts;
        scheduler.advance(Duration.ofMillis(500));
        assertEquals(before + 1, finnhub.attempts);
    }

    @Test
    void aSilentConnectionDuringMarketHoursIsReplaced() {
        FinnhubLiveQuoteSource source = source(50, ".");
        FakeConnection connection = connected(source, List.of("AAPL"));

        // The watchdog looks every 10 s; 60 s of silence is still fine, 70 s is not.
        scheduler.advance(Duration.ofSeconds(65));
        assertFalse(connection.closed);
        scheduler.advance(Duration.ofSeconds(10));

        assertTrue(connection.closed);
        assertFalse(source.isConnected());
        assertEquals(2, finnhub.attempts);
    }

    @Test
    void silenceOutsideMarketHoursIsNormal() {
        clock.set(NIGHT);
        FinnhubLiveQuoteSource source = source(50, ".");
        FakeConnection connection = connected(source, List.of("AAPL"));

        scheduler.advance(Duration.ofMinutes(30));

        assertFalse(connection.closed);
        assertTrue(source.isConnected());
        assertEquals(1, finnhub.attempts);
    }

    @Test
    void aSymbolLimitErrorGivesUpTheLowestPriorityTickers() {
        FinnhubLiveQuoteSource source = source(50, ".");
        List<String> ten = List.of("A1", "A2", "A3", "A4", "A5", "A6", "A7", "A8", "A9", "B1");
        FakeConnection connection = connected(source, ten);
        connection.sent.clear();

        connection.receive("{\"type\":\"error\",\"msg\":\"Subscribing to too many symbols\"}");
        scheduler.runDue();

        assertEquals(8, source.maxSymbols());
        assertEquals(List.of(unsub("A9"), unsub("B1")), connection.sent);
        assertTrue(source.isConnected());
    }

    @Test
    void closesAMinuteAfterNothingIsWatchedAndDoesNotReconnect() {
        FinnhubLiveQuoteSource source = source(50, ".");
        FakeConnection connection = connected(source, List.of("AAPL", "MSFT"));
        connection.sent.clear();

        source.subscribe(List.of());
        scheduler.runDue();
        assertEquals(List.of(unsub("AAPL"), unsub("MSFT")), connection.sent);

        scheduler.advance(Duration.ofSeconds(59));
        assertFalse(connection.closed);
        scheduler.advance(Duration.ofSeconds(2));
        assertTrue(connection.closed);
        assertFalse(source.isConnected());

        scheduler.advance(Duration.ofMinutes(10));
        assertEquals(1, finnhub.attempts);
    }

    @Test
    void watchingAgainBeforeTheIdleCloseKeepsTheConnection() {
        clock.set(NIGHT);
        FinnhubLiveQuoteSource source = source(50, ".");
        FakeConnection connection = connected(source, List.of("AAPL"));
        source.subscribe(List.of());
        scheduler.advance(Duration.ofSeconds(30));
        source.subscribe(List.of("AAPL"));
        scheduler.advance(Duration.ofMinutes(2));

        assertFalse(connection.closed);
        assertTrue(source.isConnected());
        assertEquals(sub("AAPL"), connection.sent.get(connection.sent.size() - 1));
    }

    @Test
    void aConnectionThatEndsBeforeItIsRecordedIsRetried() {
        FinnhubLiveQuoteSource source = source(50, ".");
        source.subscribe(List.of("AAPL"));
        scheduler.runDue();
        // The close arrives before the task that records the open connection has run.
        FakeConnection connection = finnhub.acceptAfterItCloses();
        scheduler.runDue();

        assertFalse(source.isConnected());
        assertTrue(connection.closed);
        scheduler.advance(Duration.ofMillis(500));
        assertEquals(2, finnhub.attempts);
    }

    @Test
    void refreshesWatchedTickersThatAreNotStreamedThroughRestInTurn() {
        FinnhubLiveQuoteSource source = source(2, ".");
        connected(source, List.of("AAPL", "MSFT"));
        source.onScreens(List.of("AAPL", "NVDA", "MSFT", "XOM"));
        scheduler.runDue();

        scheduler.advance(Duration.ofMillis(1200));
        scheduler.advance(Duration.ofMillis(1200));
        scheduler.advance(Duration.ofMillis(1200));

        assertEquals(List.of("NVDA", "XOM", "NVDA"), rest.asked);
        assertEquals(new Received("NVDA", new BigDecimal("100.50"), Instant.ofEpochSecond(1765990800L)), trades.get(0));
        assertEquals("XOM", trades.get(1).ticker());
    }

    @Test
    void restCoversStreamedTickersWhileTheSocketIsDown() {
        FinnhubLiveQuoteSource source = source(1, ".");
        FakeConnection connection = connected(source, List.of("AAPL"));
        source.onScreens(List.of("AAPL"));
        scheduler.advance(Duration.ofMillis(1200));
        assertTrue(rest.asked.isEmpty());

        connection.drop();
        scheduler.runDue();
        scheduler.advance(Duration.ofMillis(400));
        scheduler.advance(Duration.ofMillis(800));

        assertEquals(List.of("AAPL"), rest.asked);
    }

    @Test
    void restPausesForAMinuteWhenRateLimitedAndNeverRunsWhileTheMarketIsClosed() {
        FinnhubLiveQuoteSource source = source(1, ".");
        connected(source, List.of("AAPL"));
        source.onScreens(List.of("NVDA"));
        rest.failure = new FinnhubQuoteClient.RateLimitedException();

        scheduler.advance(Duration.ofMillis(1200));
        assertEquals(1, rest.asked.size());
        scheduler.advance(Duration.ofSeconds(59));
        assertEquals(1, rest.asked.size());
        rest.failure = null;
        scheduler.advance(Duration.ofSeconds(2));
        assertEquals(2, rest.asked.size());

        clock.set(NIGHT);
        scheduler.advance(Duration.ofMinutes(5));
        assertEquals(2, rest.asked.size());
    }

    @Test
    void closeEndsTheConnectionAndStopsEverything() {
        FinnhubLiveQuoteSource source = source(50, ".");
        FakeConnection connection = connected(source, List.of("AAPL"));

        source.close();
        scheduler.runDue();
        connection.drop();
        scheduler.advance(Duration.ofMinutes(5));

        assertTrue(connection.closed);
        assertFalse(source.isConnected());
        assertEquals(1, finnhub.attempts);
        assertFalse(finnhub.hasWaiting());
    }
}
