package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

// The push loop: batching, throttling, heartbeats, status events, slow and failed clients, caps.
class LiveStreamRegistryTest {

    private static Instant newYork(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(MarketSession.NEW_YORK).toInstant();
    }

    // Records what a stream was sent, e.g. "snapshot", "quotes AAPL=232.0000", "status REGULAR connected", ":hb".
    private static final class RecordingSink implements LiveEventSink {
        final List<String> events = new ArrayList<>();
        IOException failure;
        boolean completed;

        @Override
        public void send(String name, Object data) throws IOException {
            if (failure != null) {
                throw failure;
            }
            if (data instanceof LiveQuotesEvent quotes) {
                StringBuilder line = new StringBuilder("quotes");
                quotes.quotes().forEach(q -> line.append(' ').append(q.ticker()).append('=').append(q.price()));
                events.add(line.toString());
            } else if (data instanceof LiveStatus status) {
                events.add("status " + status.session() + (status.connected() ? " connected" : " disconnected"));
            } else {
                events.add(name);
            }
        }

        @Override
        public void comment(String text) throws IOException {
            if (failure != null) {
                throw failure;
            }
            events.add(":" + text);
        }

        @Override
        public void complete() {
            completed = true;
        }
    }

    // A source whose connection state the test sets.
    private static final class SwitchableSource extends NoLiveQuoteSource {
        volatile boolean connected;

        @Override
        public String name() {
            return "finnhub";
        }

        @Override
        public boolean isConnected() {
            return connected;
        }
    }

    private final MutableClock clock = new MutableClock(newYork("2026-12-17T11:00"));
    private final ManualScheduler scheduler = new ManualScheduler(clock);
    private final SwitchableSource source = new SwitchableSource();
    private final LivePriceService prices = new LivePriceService(source,
            new StoredCloses().close("AAPL", "2026-12-16", "230.5000").close("MSFT", "2026-12-16", "480.0000")
                    .close("NVDA", "2026-12-16", "181.0000").book(),
            scheduler, clock);
    private final LiveSubscriptionManager subscriptions = mock(LiveSubscriptionManager.class);
    private final List<Runnable> queuedSends = new ArrayList<>();
    private Executor senders = Runnable::run;

    private LiveStreamRegistry registry(int maxPerUser, int maxTotal) {
        LiveStreamRegistry registry = new LiveStreamRegistry(prices, subscriptions, scheduler, clock,
                Duration.ofSeconds(1), Duration.ofSeconds(15), maxPerUser, maxTotal, task -> senders.execute(task));
        registry.start();
        return registry;
    }

    private RecordingSink open(LiveStreamRegistry registry, String user, String client, List<String> tickers) {
        RecordingSink sink = new RecordingSink();
        LiveStream stream = registry.open(user, client, tickers, sink);
        registry.sendSnapshot(stream, prices.snapshot(tickers, List.of()));
        return sink;
    }

    private void trade(String ticker, String price) {
        prices.onTrade(ticker, new BigDecimal(price), clock.instant());
    }

    @Test
    void eachSecondEveryStreamGetsOneEventWithOnlyItsOwnChangedTickers() {
        LiveStreamRegistry registry = registry(3, 10);
        RecordingSink apple = open(registry, "ann@example.com", null, List.of("AAPL", "MSFT"));
        RecordingSink chips = open(registry, "bob@example.com", null, List.of("NVDA"));

        trade("AAPL", "231.10");
        trade("NVDA", "182.00");
        trade("AAPL", "231.20");
        trade("XOM", "111.00");
        trade("AAPL", "231.30");
        scheduler.advance(Duration.ofMillis(999));
        assertEquals(List.of("snapshot"), apple.events);

        scheduler.advance(Duration.ofMillis(1));

        assertEquals(List.of("snapshot", "quotes AAPL=231.3000"), apple.events);
        assertEquals(List.of("snapshot", "quotes NVDA=182.0000"), chips.events);
    }

    @Test
    void manyTicksInOneSecondStillMakeOneEvent() {
        LiveStreamRegistry registry = registry(3, 10);
        RecordingSink sink = open(registry, "ann@example.com", null, List.of("AAPL", "MSFT"));

        for (int i = 0; i < 100; i++) {
            clock.advance(Duration.ofMillis(9));
            trade("AAPL", "231." + (10 + i % 50));
            trade("MSFT", "481." + (10 + i % 50));
            scheduler.runDue();
        }
        scheduler.advance(Duration.ofMillis(200));

        assertEquals(List.of("snapshot", "quotes AAPL=231.5900 MSFT=481.5900"), sink.events);
    }

    @Test
    void aQuietStreamGetsNothingThenAHeartbeatEveryFifteenSeconds() {
        LiveStreamRegistry registry = registry(3, 10);
        RecordingSink sink = open(registry, "ann@example.com", null, List.of("AAPL"));

        scheduler.advance(Duration.ofSeconds(14));
        assertEquals(List.of("snapshot"), sink.events);
        scheduler.advance(Duration.ofSeconds(1));
        assertEquals(List.of("snapshot", ":hb"), sink.events);

        // Quotes count as activity: no heartbeat while prices flow.
        for (int i = 0; i < 20; i++) {
            trade("AAPL", "231." + (10 + i));
            scheduler.advance(Duration.ofSeconds(1));
        }
        assertEquals(22, sink.events.size());
        assertTrue(sink.events.subList(2, 22).stream().allMatch(e -> e.startsWith("quotes")));
    }

    @Test
    void announcesWhenTheFeedConnectsAndWhenTheSessionChanges() {
        clock.set(newYork("2026-12-17T09:29:57"));
        LiveStreamRegistry registry = registry(3, 10);
        scheduler.advance(Duration.ofSeconds(1));
        RecordingSink sink = open(registry, "ann@example.com", null, List.of("AAPL"));

        source.connected = true;
        scheduler.advance(Duration.ofSeconds(1));
        assertEquals(List.of("snapshot", "status PRE connected"), sink.events);

        scheduler.advance(Duration.ofSeconds(1));
        assertEquals(List.of("snapshot", "status PRE connected", "status REGULAR connected"), sink.events);

        scheduler.advance(Duration.ofSeconds(5));
        assertEquals(3, sink.events.size());
    }

    @Test
    void aSlowClientGetsTheChangesThatPiledUpInItsNextEvent() {
        senders = queuedSends::add;
        LiveStreamRegistry registry = registry(3, 10);
        RecordingSink sink = open(registry, "ann@example.com", null, List.of("AAPL", "MSFT"));

        trade("AAPL", "231.10");
        scheduler.advance(Duration.ofSeconds(1));
        assertEquals(1, queuedSends.size());

        // That send has not gone out yet: later ticks pile up instead of queueing more sends.
        trade("MSFT", "481.00");
        scheduler.advance(Duration.ofSeconds(1));
        trade("AAPL", "231.20");
        scheduler.advance(Duration.ofSeconds(1));
        assertEquals(1, queuedSends.size());

        // When it runs it takes everything that piled up, at the latest prices, in one event.
        queuedSends.remove(0).run();
        assertEquals(List.of("snapshot", "quotes AAPL=231.2000 MSFT=481.0000"), sink.events);
        scheduler.advance(Duration.ofSeconds(1));
        assertTrue(queuedSends.isEmpty());
    }

    @Test
    void nothingIsPushedAheadOfTheSnapshot() {
        LiveStreamRegistry registry = registry(3, 10);
        RecordingSink sink = new RecordingSink();
        LiveStream stream = registry.open("ann@example.com", null, List.of("AAPL"), sink);

        trade("AAPL", "231.10");
        scheduler.advance(Duration.ofSeconds(1));
        assertTrue(sink.events.isEmpty());

        registry.sendSnapshot(stream, prices.snapshot(List.of("AAPL"), List.of()));
        trade("AAPL", "231.20");
        scheduler.advance(Duration.ofSeconds(1));
        assertEquals(List.of("snapshot", "quotes AAPL=231.2000"), sink.events);
    }

    @Test
    void aClientThatHasGoneIsDroppedOnTheNextSend() {
        LiveStreamRegistry registry = registry(3, 10);
        RecordingSink gone = open(registry, "ann@example.com", null, List.of("AAPL"));
        RecordingSink staying = open(registry, "bob@example.com", null, List.of("AAPL"));
        gone.failure = new IOException("Broken pipe");

        trade("AAPL", "231.10");
        scheduler.advance(Duration.ofSeconds(1));

        assertEquals(1, registry.openStreams());
        assertEquals(List.of("snapshot", "quotes AAPL=231.1000"), staying.events);
        verify(subscriptions).streamClosed(1L);
    }

    @Test
    void streamsAreCappedPerUserAndInTotal() {
        LiveStreamRegistry registry = registry(2, 3);
        open(registry, "ann@example.com", null, List.of("AAPL"));
        open(registry, "ANN@example.com".toLowerCase(), null, List.of("AAPL"));

        LiveRequestException perUser = assertThrows(LiveRequestException.class,
                () -> open(registry, "ann@example.com", null, List.of("AAPL")));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, perUser.getStatus());

        open(registry, "bob@example.com", null, List.of("AAPL"));
        LiveRequestException total = assertThrows(LiveRequestException.class,
                () -> open(registry, "cat@example.com", null, List.of("AAPL")));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, total.getStatus());
        assertEquals(3, registry.openStreams());
    }

    @Test
    void aTabReconnectingWithItsClientIdReplacesItsOldStream() {
        LiveStreamRegistry registry = registry(1, 10);
        RecordingSink first = open(registry, "ann@example.com", "tab-1", List.of("AAPL"));

        RecordingSink second = open(registry, "ann@example.com", "tab-1", List.of("AAPL", "MSFT"));

        assertTrue(first.completed);
        assertFalse(second.completed);
        assertEquals(1, registry.openStreams());
        verify(subscriptions).streamClosed(1L);
        verify(subscriptions).streamOpened(2L, List.of("AAPL", "MSFT"));
        // Another tab is still a new stream, over this user's cap of one.
        assertThrows(LiveRequestException.class, () -> open(registry, "ann@example.com", "tab-2", List.of("AAPL")));
    }

    @Test
    void stopEndsEveryStreamAndIsSafeToRepeat() {
        LiveStreamRegistry registry = registry(3, 10);
        RecordingSink a = open(registry, "ann@example.com", null, List.of("AAPL"));
        RecordingSink b = open(registry, "bob@example.com", null, List.of("AAPL"));

        registry.stop();
        registry.stop();

        assertTrue(a.completed);
        assertTrue(b.completed);
        assertEquals(0, registry.openStreams());
        trade("AAPL", "231.10");
        scheduler.advance(Duration.ofSeconds(5));
        assertEquals(List.of("snapshot"), a.events);
    }
}
