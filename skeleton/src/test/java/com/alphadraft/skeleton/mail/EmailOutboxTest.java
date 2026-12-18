package com.alphadraft.skeleton.mail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import org.junit.jupiter.api.Test;

// Sending in the background: the caller never waits, temporary failures are retried, others are not.
class EmailOutboxTest {

    private static final List<Duration> FAST = List.of(Duration.ofMillis(5), Duration.ofMillis(5));
    private static final EmailMessage MESSAGE = new EmailMessage("a@example.com", "s", "t", "h", Map.of());

    private static EmailSender sender(AtomicInteger calls, IntConsumer onCall) {
        return new EmailSender() {
            @Override
            public void send(EmailMessage message) {
                onCall.accept(calls.incrementAndGet());
            }

            @Override
            public String name() {
                return "test";
            }
        };
    }

    @Test
    void theCallerDoesNotWaitForASlowProvider() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch sent = new CountDownLatch(1);
        try (EmailOutbox outbox = new EmailOutbox(sender(new AtomicInteger(), call -> {
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            sent.countDown();
        }), FAST)) {
            outbox.add(MESSAGE);
            assertEquals(1, sent.getCount(), "add returned while the provider was still busy");
            release.countDown();
            assertTrue(sent.await(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void aTemporaryFailureIsTriedAgain() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch sent = new CountDownLatch(1);
        try (EmailOutbox outbox = new EmailOutbox(sender(calls, call -> {
            if (call < 3) {
                throw new EmailSendException("busy", true);
            }
            sent.countDown();
        }), FAST)) {
            outbox.add(MESSAGE);
            assertTrue(sent.await(5, TimeUnit.SECONDS));
        }
        assertEquals(3, calls.get());
    }

    @Test
    void aPermanentFailureIsNotRetriedAndTheNextEmailStillGoes() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch second = new CountDownLatch(1);
        try (EmailOutbox outbox = new EmailOutbox(sender(calls, call -> {
            if (call == 1) {
                throw new EmailSendException("wrong key", false);
            }
            second.countDown();
        }), FAST)) {
            outbox.add(MESSAGE);
            outbox.add(MESSAGE);
            assertTrue(second.await(5, TimeUnit.SECONDS));
            Thread.sleep(50);
        }
        assertEquals(2, calls.get());
    }
}
