package com.alphadraft.skeleton.dev;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

// The dev profile's clock. It tells the real time, except on the thread where DemoDataSeeder replays the
// past: there it reads the moment the seeder has reached, so joins, picks, calls, scores and the league
// log carry believable dates instead of all saying "just now". Requests and scheduled jobs on other
// threads always see the real time. The seeder always returns its thread to real time.
public class DevClock extends Clock {

    private final Clock real;
    private final ThreadLocal<Instant> replaying = new ThreadLocal<>();

    public DevClock() {
        this(Clock.systemUTC());
    }

    DevClock(Clock real) {
        this.real = real;
    }

    @Override
    public Instant instant() {
        Instant at = replaying.get();
        return at != null ? at : real.instant();
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    // A view in another zone that still follows this clock, replay included.
    @Override
    public Clock withZone(ZoneId zone) {
        if (zone.equals(getZone())) {
            return this;
        }
        DevClock source = this;
        return new Clock() {
            @Override
            public Instant instant() {
                return source.instant();
            }

            @Override
            public ZoneId getZone() {
                return zone;
            }

            @Override
            public Clock withZone(ZoneId other) {
                return source.withZone(other);
            }
        };
    }

    public Instant realTime() {
        return real.instant();
    }

    public boolean isReplaying() {
        return replaying.get() != null;
    }

    // Moves the replay to a moment, never past the real time.
    public void replayAt(Instant at) {
        Instant now = real.instant();
        replaying.set(at.isAfter(now) ? now : at);
    }

    public void advance(Duration step) {
        replayAt(instant().plus(step));
    }

    public void backToRealTime() {
        replaying.remove();
    }
}
