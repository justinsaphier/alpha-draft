package com.alphadraft.skeleton.price.live;

import java.time.Duration;

// The scheduling the live-price classes need, behind an interface so tests can move time by hand
// instead of sleeping. ExecutorLiveScheduler is the real one.
public interface LiveScheduler {

    Task schedule(Runnable task, Duration delay);

    // Runs the task repeatedly, waiting delay between the end of one run and the start of the next.
    Task scheduleWithFixedDelay(Runnable task, Duration initialDelay, Duration delay);

    default void execute(Runnable task) {
        schedule(task, Duration.ZERO);
    }

    interface Task {
        void cancel();
    }
}
