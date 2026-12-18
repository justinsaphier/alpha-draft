package com.alphadraft.skeleton.dev;

import com.alphadraft.skeleton.league.Notifier;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// The dev profile's email: never sent, written to the log in full instead, so a password-reset link can
// be followed on this machine. The messages the demo seeder's own actions cause (draft alerts, scored
// months) are counted rather than printed one by one.
public class DevLogNotifier implements Notifier {

    private static final Logger log = LoggerFactory.getLogger(DevLogNotifier.class);

    private final ThreadLocal<AtomicInteger> held = new ThreadLocal<>();

    @Override
    public void send(String to, String subject, String body) {
        AtomicInteger count = held.get();
        if (count != null) {
            count.incrementAndGet();
            return;
        }
        log.info("Email to {} (dev: not sent)\nSubject: {}\n{}", to, subject, body);
    }

    @Override
    public boolean isQuiet() {
        return held.get() != null;
    }

    // Runs work on this thread without printing its messages, then says how many there were.
    public <T> T quietly(Supplier<T> work) {
        AtomicInteger count = new AtomicInteger();
        held.set(count);
        try {
            return work.get();
        } finally {
            held.remove();
            if (count.get() > 0) {
                log.info("{} demo league emails were not printed (they would have gone to the demo players)", count.get());
            }
        }
    }
}
