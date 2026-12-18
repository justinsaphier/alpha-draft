package com.alphadraft.skeleton.price.live;

import java.time.Duration;

// How long to wait before reconnecting: exponential backoff with "equal jitter". Retry n (counting
// from 0) waits between half and all of min(max, base x 2^n). The jitter spreads reconnects out, so
// a restart or a Finnhub outage does not make every attempt land at the same moment.
public final class Backoff {

    private final long baseMillis;
    private final long maxMillis;

    public Backoff(Duration base, Duration max) {
        if (base.isNegative() || base.isZero() || max.compareTo(base) < 0) {
            throw new IllegalArgumentException("Backoff needs 0 < base <= max");
        }
        this.baseMillis = base.toMillis();
        this.maxMillis = max.toMillis();
    }

    // random is a number in [0, 1), e.g. from Math.random(); tests pass fixed values.
    public Duration delay(int attempt, double random) {
        long ceiling = maxMillis;
        int doublings = Math.max(0, attempt);
        // Stop doubling once past the cap, so the shift can never overflow.
        if (doublings < 62 && baseMillis <= (maxMillis >> Math.min(doublings, 62))) {
            ceiling = Math.min(maxMillis, baseMillis << doublings);
        }
        long half = ceiling / 2;
        double clamped = Math.min(Math.max(random, 0), 1);
        return Duration.ofMillis(half + (long) Math.floor(clamped * (ceiling - half)));
    }
}
