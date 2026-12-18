package com.alphadraft.skeleton.league;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

// Which teams have the draft room open, so players can see who is there. The draft room asks for the
// board every few seconds, and that is what counts as being in it. Kept in memory only: after a restart
// it fills up again within seconds.
@Component
public class DraftPresence {

    // Longer than the slowest the draft room polls (20 s in the lobby), with room for one lost request.
    private static final Duration STILL_HERE = Duration.ofSeconds(50);

    private final Map<Long, Instant> lastSeen = new ConcurrentHashMap<>();
    private final Clock clock;

    public DraftPresence(Clock clock) {
        this.clock = clock;
    }

    void seen(long teamId) {
        lastSeen.put(teamId, clock.instant());
    }

    List<Long> present(List<Long> teamIds) {
        Instant since = clock.instant().minus(STILL_HERE);
        lastSeen.values().removeIf(at -> at.isBefore(since));
        return teamIds.stream().filter(lastSeen::containsKey).sorted().toList();
    }
}
