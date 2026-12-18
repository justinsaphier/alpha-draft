package com.alphadraft.skeleton.price.live;

import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

// The open /prices/live/stream connections. Once per push interval (a second by default) the push
// loop collects the tickers whose quote changed and gives each stream one "quotes" event with only
// its own changed tickers. It also sends "status" when the feed connects or disconnects or the
// market session changes, and a comment heartbeat to any stream that has been quiet for 15 s.
//
// Each stream is sent to on a pooled thread, one send at a time; see LiveStream for how a slow
// client is handled. Streams are capped per user (app.live.max-streams-per-user) and in total
// (app.live.max-streams). A page that reconnects with the same client id replaces its old stream
// instead of counting twice.
@Component
public class LiveStreamRegistry {

    private static final Logger log = LoggerFactory.getLogger(LiveStreamRegistry.class);

    private final LivePriceService prices;
    private final LiveSubscriptionManager subscriptions;
    private final LiveScheduler scheduler;
    private final Clock clock;
    private final Duration pushInterval;
    private final Duration heartbeat;
    private final int maxPerUser;
    private final int maxTotal;
    private final Executor senders;
    private final Map<Long, LiveStream> streams = new ConcurrentHashMap<>();
    private final AtomicLong ids = new AtomicLong();
    private final AtomicBoolean started = new AtomicBoolean();
    private LiveScheduler.Task loop;
    // Only touched by the push loop.
    private LiveStatus lastStatus;

    @Autowired
    public LiveStreamRegistry(LivePriceService prices, LiveSubscriptionManager subscriptions, LiveScheduler scheduler,
                              Clock clock,
                              @Value("${app.live.push-interval-ms:1000}") long pushIntervalMs,
                              @Value("${app.live.heartbeat-ms:15000}") long heartbeatMs,
                              @Value("${app.live.max-streams-per-user:3}") int maxPerUser,
                              @Value("${app.live.max-streams:200}") int maxTotal) {
        this(prices, subscriptions, scheduler, clock, Duration.ofMillis(Math.max(100, pushIntervalMs)),
                Duration.ofMillis(heartbeatMs), maxPerUser, maxTotal, senderPool(maxTotal));
    }

    LiveStreamRegistry(LivePriceService prices, LiveSubscriptionManager subscriptions, LiveScheduler scheduler,
                       Clock clock, Duration pushInterval, Duration heartbeat, int maxPerUser, int maxTotal,
                       Executor senders) {
        this.prices = prices;
        this.subscriptions = subscriptions;
        this.scheduler = scheduler;
        this.clock = clock;
        this.pushInterval = pushInterval;
        this.heartbeat = heartbeat;
        this.maxPerUser = maxPerUser;
        this.maxTotal = maxTotal;
        this.senders = senders;
    }

    // Threads are made only while sends are in flight, at most one per stream.
    private static ExecutorService senderPool(int maxTotal) {
        AtomicInteger count = new AtomicInteger();
        return new ThreadPoolExecutor(0, Math.max(1, maxTotal), 60, TimeUnit.SECONDS, new SynchronousQueue<>(), runnable -> {
            Thread thread = new Thread(runnable, "live-push-" + count.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (started.compareAndSet(false, true)) {
            loop = scheduler.scheduleWithFixedDelay(this::pushTick, pushInterval, pushInterval);
        }
    }

    // Registers a new stream; send its snapshot next with sendSnapshot. Throws LiveRequestException
    // (429 or 503) when the user or the server already has as many streams as allowed.
    public LiveStream open(String user, String client, List<String> tickers, LiveEventSink sink) {
        LiveStream replaced = null;
        LiveStream stream;
        synchronized (this) {
            if (client != null) {
                replaced = streams.values().stream()
                        .filter(s -> user.equals(s.user()) && client.equals(s.client()))
                        .findFirst().orElse(null);
            }
            int freed = replaced == null ? 0 : 1;
            long mine = streams.values().stream().filter(s -> user.equals(s.user())).count() - freed;
            if (mine >= maxPerUser) {
                throw new LiveRequestException(HttpStatus.TOO_MANY_REQUESTS, "You already have " + maxPerUser
                        + " live price streams open. Close a tab, or wait a few seconds and try again.");
            }
            if (streams.size() - freed >= maxTotal) {
                throw new LiveRequestException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Live prices are busy right now. Prices will keep updating every few seconds instead.");
            }
            stream = new LiveStream(ids.incrementAndGet(), user, client, tickers, sink, clock.instant());
            if (replaced != null) {
                closed(replaced);
            }
            streams.put(stream.id(), stream);
        }
        if (replaced != null) {
            complete(replaced);
        }
        subscriptions.streamOpened(stream.id(), tickers);
        return stream;
    }

    // The first event of every stream. A new stream is busy until this is sent, so no push can go
    // out ahead of it.
    public void sendSnapshot(LiveStream stream, LiveSnapshot snapshot) {
        try {
            stream.sink().send("snapshot", snapshot);
            stream.sentAt(clock.instant());
        } catch (IOException e) {
            closed(stream);
        } catch (RuntimeException e) {
            close(stream);
        } finally {
            stream.release();
        }
    }

    // The connection ended on its own (client left, timeout, error): forget the stream.
    public void closed(LiveStream stream) {
        if (stream.markClosed()) {
            streams.remove(stream.id());
            subscriptions.streamClosed(stream.id());
        }
    }

    // Ends a stream from this side.
    public void close(LiveStream stream) {
        closed(stream);
        complete(stream);
    }

    public int openStreams() {
        return streams.size();
    }

    void pushTick() {
        Instant now = clock.instant();
        Set<String> changed = prices.drainChanged();
        LiveStatus status = prices.status();
        LiveStatus announce = null;
        if (!status.sameAs(lastStatus)) {
            // Streams opened before the first tick got the current status in their snapshot.
            announce = lastStatus == null ? null : status;
            lastStatus = status;
        }
        for (LiveStream stream : streams.values()) {
            stream.offer(changed, announce, now, heartbeat);
            if (stream.hasWork() && stream.tryAcquire()) {
                try {
                    senders.execute(() -> flush(stream));
                } catch (RejectedExecutionException e) {
                    // Every sender is busy: the work stays queued for the next tick.
                    stream.release();
                }
            }
        }
    }

    private void flush(LiveStream stream) {
        try {
            LiveStream.Work work = stream.take();
            Instant now = clock.instant();
            boolean sent = false;
            if (work.status() != null) {
                stream.sink().send("status", work.status());
                sent = true;
            }
            if (!work.tickers().isEmpty()) {
                List<String> ordered = stream.tickers().stream().filter(work.tickers()::contains).toList();
                List<LiveQuote> quotes = List.copyOf(prices.latest(ordered).values());
                if (!quotes.isEmpty()) {
                    stream.sink().send("quotes", new LiveQuotesEvent(now, MarketSession.at(now), quotes));
                    sent = true;
                }
            }
            if (!sent && work.heartbeat()) {
                stream.sink().comment("hb");
                sent = true;
            }
            if (sent) {
                stream.sentAt(now);
            }
        } catch (IOException e) {
            // The client has gone; the servlet container finishes the response itself.
            log.debug("Live price stream {} ended: {}", stream.id(), e.toString());
            closed(stream);
        } catch (RuntimeException e) {
            log.debug("Live price stream {} failed: {}", stream.id(), e.toString());
            close(stream);
        } finally {
            stream.release();
        }
    }

    private static void complete(LiveStream stream) {
        try {
            stream.sink().complete();
        } catch (RuntimeException e) {
            // Already finished.
        }
    }

    @PreDestroy
    public void stop() {
        if (loop != null) {
            loop.cancel();
        }
        for (LiveStream stream : List.copyOf(streams.values())) {
            close(stream);
        }
        if (senders instanceof ExecutorService service) {
            service.shutdownNow();
        }
    }
}
