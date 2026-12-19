package com.alphadraft.skeleton.auth;

import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

// What JwtAuthenticationFilter checks about the account behind a token: that it still exists, its
// current role (so a role change applies without signing in again), and when its password last
// changed. Tokens now last 30 days, so these come from the database rather than from the token.
//
// Answers are kept for half a minute, so pages that poll every minute cost about one indexed lookup
// per player instead of one per request. A password change on this server clears the account's answer
// straight away and again once the change commits, so no request can keep the old one.
@Component
public class AccountLookup {

    static final Duration CACHE_FOR = Duration.ofSeconds(30);

    // Only accounts with a valid signed token are looked up, so this is a safety cap, not an eviction policy.
    private static final int MAX_ENTRIES = 10_000;

    public record Account(Role role, Instant credentialsChangedAt) {

        // The same rule as User.acceptsTokenIssuedAt.
        public boolean accepts(Instant issuedAt) {
            return credentialsChangedAt == null || (issuedAt != null && !issuedAt.isBefore(credentialsChangedAt));
        }
    }

    // account is empty when there is no such user. A cleared entry (current = false) always reloads.
    // asOf is a System.nanoTime reading: a lookup that started before a clear cannot overwrite it.
    private record Entry(Optional<Account> account, long asOf, boolean current) {
    }

    private final UserRepository users;
    private final LongSupplier nanoTime;
    private final Map<String, Entry> cache = new ConcurrentHashMap<>();

    @Autowired
    public AccountLookup(UserRepository users) {
        this(users, System::nanoTime);
    }

    AccountLookup(UserRepository users, LongSupplier nanoTime) {
        this.users = users;
        this.nanoTime = nanoTime;
    }

    // The account as it is now, or empty if it no longer exists. Throws if the database cannot be reached.
    public Optional<Account> find(String email) {
        long started = nanoTime.getAsLong();
        Entry cached = cache.get(email);
        if (cached != null && cached.current() && started - cached.asOf() < CACHE_FOR.toNanos()) {
            return cached.account();
        }
        Optional<Account> account = users.findByEmail(email)
                .map(user -> new Account(user.getRole(), user.getCredentialsChangedAt()));
        if (cache.size() >= MAX_ENTRIES) {
            cache.clear();
        }
        cache.merge(email, new Entry(account, started, true),
                (existing, loaded) -> existing.asOf() > loaded.asOf() ? existing : loaded);
        return account;
    }

    // Call when the account's password or role changes. Inside a transaction the answer is cleared again
    // after the commit, in case a request read the old row while the change was being written.
    public void forget(String email) {
        clear(email);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    clear(email);
                }
            });
        }
    }

    private void clear(String email) {
        cache.put(email, new Entry(Optional.empty(), nanoTime.getAsLong(), false));
    }
}
