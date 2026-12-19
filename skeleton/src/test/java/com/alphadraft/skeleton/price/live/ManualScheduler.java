package com.alphadraft.skeleton.price.live;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// A LiveScheduler that only runs tasks when the test says so, at the times on a MutableClock.
// Single-threaded: everything runs on the test's thread.
final class ManualScheduler implements LiveScheduler {

    private final MutableClock clock;
    private final List<Entry> entries = new ArrayList<>();
    private long sequence;

    ManualScheduler(MutableClock clock) {
        this.clock = clock;
    }

    private final class Entry implements Task {
        private final Runnable task;
        private final Duration period;
        private final long order = sequence++;
        private Instant due;
        private boolean cancelled;

        Entry(Runnable task, Instant due, Duration period) {
            this.task = task;
            this.due = due;
            this.period = period;
        }

        @Override
        public void cancel() {
            cancelled = true;
        }
    }

    @Override
    public Task schedule(Runnable task, Duration delay) {
        return add(new Entry(task, clock.instant().plus(delay), null));
    }

    @Override
    public Task scheduleWithFixedDelay(Runnable task, Duration initialDelay, Duration delay) {
        Duration period = delay.isZero() || delay.isNegative() ? Duration.ofMillis(1) : delay;
        return add(new Entry(task, clock.instant().plus(initialDelay), period));
    }

    private Entry add(Entry entry) {
        entries.add(entry);
        return entry;
    }

    // Runs every task due by now, including ones those tasks schedule for now.
    void runDue() {
        while (true) {
            Entry next = earliest(clock.instant());
            if (next == null) {
                return;
            }
            if (next.period == null) {
                entries.remove(next);
            } else {
                next.due = clock.instant().plus(next.period);
            }
            next.task.run();
        }
    }

    // Moves time forward, running each task at the moment it is due.
    void advance(Duration by) {
        Instant end = clock.instant().plus(by);
        runDue();
        while (true) {
            Entry next = earliest(end);
            if (next == null) {
                break;
            }
            if (next.due.isAfter(clock.instant())) {
                clock.set(next.due);
            }
            runDue();
        }
        clock.set(end);
        runDue();
    }

    // How many one-off tasks are waiting (periodic loops not counted).
    long pendingOneOffs() {
        return entries.stream().filter(e -> !e.cancelled && e.period == null).count();
    }

    private Entry earliest(Instant notAfter) {
        entries.removeIf(e -> e.cancelled);
        return entries.stream()
                .filter(e -> !e.due.isAfter(notAfter))
                .min(Comparator.comparing((Entry e) -> e.due).thenComparingLong(e -> e.order))
                .orElse(null);
    }
}
