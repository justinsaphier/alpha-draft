package com.alphadraft.skeleton.research;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

// A token bucket: at most perMinute calls a minute, with unused calls saved up to that same number.
class CallBudget {

    private final int perMinute;
    private final Clock clock;
    private double tokens;
    private Instant filledAt;
    private Instant pausedUntil = Instant.MIN;

    CallBudget(int perMinute, Clock clock) {
        this.perMinute = Math.max(0, perMinute);
        this.clock = clock;
        this.tokens = this.perMinute;
        this.filledAt = clock.instant();
    }

    synchronized boolean tryTake() {
        Instant now = clock.instant();
        if (now.isBefore(pausedUntil)) {
            return false;
        }
        double earned = Duration.between(filledAt, now).toMillis() / 60_000.0 * perMinute;
        tokens = Math.min(perMinute, tokens + Math.max(0, earned));
        filledAt = now;
        if (tokens < 1) {
            return false;
        }
        tokens -= 1;
        return true;
    }

    synchronized void pauseFor(Duration pause) {
        pausedUntil = clock.instant().plus(pause);
    }
}
