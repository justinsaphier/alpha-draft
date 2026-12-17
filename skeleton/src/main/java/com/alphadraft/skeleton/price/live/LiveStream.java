package com.alphadraft.skeleton.price.live;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

// One open /prices/live/stream connection and the work waiting for it. The push loop adds work;
// one send at a time takes it. While a send is in flight (a slow client), new changes pile up here
// and go out together in the next push, so a slow client gets fewer, fuller events and never holds
// up anyone else.
public final class LiveStream {

    record Work(Set<String> tickers, LiveStatus status, boolean heartbeat) {
    }

    private final long id;
    private final String user;
    private final String client;
    private final List<String> tickers;
    private final Set<String> watched;
    private final LiveEventSink sink;
    // Starts busy: nothing may be pushed before the snapshot has been sent.
    private final AtomicBoolean busy = new AtomicBoolean(true);
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile Instant lastSentAt;

    // Guarded by this.
    private final Set<String> pendingTickers = new LinkedHashSet<>();
    private LiveStatus pendingStatus;
    private boolean heartbeatDue;

    LiveStream(long id, String user, String client, List<String> tickers, LiveEventSink sink, Instant openedAt) {
        this.id = id;
        this.user = user;
        this.client = client;
        this.tickers = List.copyOf(tickers);
        this.watched = Set.copyOf(tickers);
        this.sink = sink;
        this.lastSentAt = openedAt;
    }

    public long id() {
        return id;
    }

    String user() {
        return user;
    }

    String client() {
        return client;
    }

    public List<String> tickers() {
        return tickers;
    }

    LiveEventSink sink() {
        return sink;
    }

    synchronized void offer(Set<String> changed, LiveStatus status, Instant now, Duration heartbeat) {
        for (String ticker : changed) {
            if (watched.contains(ticker)) {
                pendingTickers.add(ticker);
            }
        }
        if (status != null) {
            pendingStatus = status;
        }
        if (Duration.between(lastSentAt, now).compareTo(heartbeat) >= 0) {
            heartbeatDue = true;
        }
    }

    synchronized boolean hasWork() {
        return !pendingTickers.isEmpty() || pendingStatus != null || heartbeatDue;
    }

    synchronized Work take() {
        Work work = new Work(Set.copyOf(pendingTickers), pendingStatus, heartbeatDue);
        pendingTickers.clear();
        pendingStatus = null;
        heartbeatDue = false;
        return work;
    }

    boolean tryAcquire() {
        return !closed.get() && busy.compareAndSet(false, true);
    }

    void release() {
        busy.set(false);
    }

    void sentAt(Instant when) {
        lastSentAt = when;
    }

    // True the first time only, so closing is done once.
    boolean markClosed() {
        return closed.compareAndSet(false, true);
    }

    boolean isClosed() {
        return closed.get();
    }
}
