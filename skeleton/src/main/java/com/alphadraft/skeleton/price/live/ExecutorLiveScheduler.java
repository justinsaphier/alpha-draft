package com.alphadraft.skeleton.price.live;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// LiveScheduler on daemon threads. A task that throws is logged and, if periodic, keeps running:
// a plain ScheduledExecutorService would silently stop repeating it.
public class ExecutorLiveScheduler implements LiveScheduler, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(ExecutorLiveScheduler.class);

    private final ScheduledExecutorService executor;

    public ExecutorLiveScheduler(String name, int threads) {
        AtomicInteger count = new AtomicInteger();
        this.executor = Executors.newScheduledThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, threads == 1 ? name : name + "-" + count.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public Task schedule(Runnable task, Duration delay) {
        try {
            ScheduledFuture<?> future = executor.schedule(guarded(task), delay.toMillis(), TimeUnit.MILLISECONDS);
            return () -> future.cancel(false);
        } catch (RejectedExecutionException e) {
            // Shutting down: nothing more runs.
            return () -> { };
        }
    }

    @Override
    public Task scheduleWithFixedDelay(Runnable task, Duration initialDelay, Duration delay) {
        try {
            ScheduledFuture<?> future = executor.scheduleWithFixedDelay(guarded(task),
                    initialDelay.toMillis(), Math.max(1, delay.toMillis()), TimeUnit.MILLISECONDS);
            return () -> future.cancel(false);
        } catch (RejectedExecutionException e) {
            return () -> { };
        }
    }

    private static Runnable guarded(Runnable task) {
        return () -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                log.warn("Live price task failed: {}", e.toString());
            }
        };
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
