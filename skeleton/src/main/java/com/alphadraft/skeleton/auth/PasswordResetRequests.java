package com.alphadraft.skeleton.auth;

import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

// The front door for "Forgot password?". It limits how often a link can be asked for (per email, so
// nobody's inbox is flooded and the daily email allowance lasts; per IP address, so one visitor cannot
// work through a list), then does the work on its own thread. The answer is therefore the same, and
// takes the same time, whether or not the email has an account and whether or not a limit was hit.
@Component
public class PasswordResetRequests {

    static final int PER_EMAIL_AN_HOUR = 3;
    // A shared campus or office address can hold a whole league, so this is more generous.
    static final int PER_ADDRESS_AN_HOUR = 20;

    private static final Logger log = LoggerFactory.getLogger(PasswordResetRequests.class);

    private final PasswordService passwords;
    private final RateLimiter byEmail;
    private final RateLimiter byAddress;
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(200), task -> {
                Thread thread = new Thread(task, "password-reset");
                thread.setDaemon(true);
                return thread;
            });

    public PasswordResetRequests(PasswordService passwords, Clock clock) {
        this.passwords = passwords;
        this.byEmail = new RateLimiter(PER_EMAIL_AN_HOUR, Duration.ofHours(1), clock);
        this.byAddress = new RateLimiter(PER_ADDRESS_AN_HOUR, Duration.ofHours(1), clock);
    }

    public void request(String email, String clientAddress) {
        if (email == null || email.isBlank() || email.length() > 254) {
            return;
        }
        String wanted = email.trim().toLowerCase(Locale.ROOT);
        if (!byAddress.tryAcquire(clientAddress)) {
            log.info("Password reset not sent: too many requests from one address this hour");
            return;
        }
        if (!byEmail.tryAcquire(wanted)) {
            log.info("Password reset not sent: too many requests for one email this hour");
            return;
        }
        try {
            worker.execute(() -> send(wanted));
        } catch (RejectedExecutionException e) {
            log.warn("Password reset not sent: too many are waiting");
        }
    }

    private void send(String email) {
        try {
            passwords.requestReset(email);
        } catch (RuntimeException e) {
            log.warn("Password reset link could not be made: {}", e.toString());
        }
    }

    @PreDestroy
    void stop() {
        worker.shutdown();
    }
}
