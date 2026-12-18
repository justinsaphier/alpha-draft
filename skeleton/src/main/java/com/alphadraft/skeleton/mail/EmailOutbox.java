package com.alphadraft.skeleton.mail;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Sends email on its own thread, so a slow provider never holds up a request or a league action. A
// temporary failure is tried again after a pause that grows; a permanent one is logged once. Nothing
// here ever throws to the caller.
public class EmailOutbox implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(EmailOutbox.class);
    private static final List<Duration> PAUSES = List.of(Duration.ofSeconds(2), Duration.ofSeconds(15), Duration.ofSeconds(90));
    // Far more than a day of free email: past this the provider is down, and memory matters more.
    private static final int MAX_WAITING = 500;

    private final EmailSender sender;
    private final List<Duration> pauses;
    private final AtomicInteger waiting = new AtomicInteger();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "email-outbox");
        thread.setDaemon(true);
        return thread;
    });

    public EmailOutbox(EmailSender sender) {
        this(sender, PAUSES);
    }

    EmailOutbox(EmailSender sender, List<Duration> pauses) {
        this.sender = sender;
        this.pauses = pauses;
    }

    public void add(EmailMessage message) {
        if (waiting.incrementAndGet() > MAX_WAITING) {
            waiting.decrementAndGet();
            log.warn("Email to {} dropped: {} are already waiting to be sent", message.to(), MAX_WAITING);
            return;
        }
        schedule(message, 0, Duration.ZERO);
    }

    private void schedule(EmailMessage message, int attempt, Duration pause) {
        try {
            worker.schedule(() -> attempt(message, attempt), pause.toMillis(), TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException e) {
            waiting.decrementAndGet();
            log.warn("Email to {} not sent: the server is shutting down", message.to());
        }
    }

    private void attempt(EmailMessage message, int attempt) {
        try {
            sender.send(message);
            waiting.decrementAndGet();
        } catch (EmailSendException e) {
            if (e.isTemporary() && attempt < pauses.size()) {
                log.info("Email to {} will be tried again: {}", message.to(), e.getMessage());
                schedule(message, attempt + 1, pauses.get(attempt));
                return;
            }
            waiting.decrementAndGet();
            log.warn("Email to {} failed: {}", message.to(), e.getMessage());
        } catch (RuntimeException e) {
            waiting.decrementAndGet();
            log.warn("Email to {} failed: {}", message.to(), e.toString());
        }
    }

    // Gives the message being sent a moment to finish when the server stops.
    @Override
    public void close() {
        worker.shutdown();
        try {
            if (!worker.awaitTermination(5, TimeUnit.SECONDS)) {
                worker.shutdownNow();
            }
        } catch (InterruptedException e) {
            worker.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
