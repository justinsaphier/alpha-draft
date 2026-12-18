package com.alphadraft.skeleton.price.live;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Decides which tickers get one of the live feed's symbols (50 on Finnhub's free plan):
//   1. stocks drafted in leagues that are drafting, in preseason or in season. In-season leagues
//      come first because their prices move the standings, then preseason, then drafting;
//   2. tickers open on players' screens, most-watched first;
//   3. nothing else.
// Within a group the most-watched go first. Ties keep the tickers that are already streaming, so a
// watcher joining or leaving at the edge of the budget does not swap symbols back and forth; the
// last tie-break is the ticker, so the plan is the same every time.
// Watched tickers that do not fit are the overflow, which Finnhub refreshes through REST instead.
public final class SubscriptionPlanner {

    // Lower tier = more important. A ticker drafted in several leagues takes its best tier.
    public static final int IN_SEASON = 0;
    public static final int PRESEASON = 1;
    public static final int DRAFTING = 2;
    static final int WATCHED_ONLY = 3;

    public record Plan(List<String> stream, List<String> overflow) {
    }

    private SubscriptionPlanner() {
    }

    // drafted: ticker -> tier. watchers: ticker -> how many open screens want it.
    // current: what is streaming now. cap: how many symbols the feed allows.
    public static Plan plan(Map<String, Integer> drafted, Map<String, Integer> watchers,
                            Collection<String> current, int cap) {
        Set<String> streaming = new HashSet<>(current);
        Set<String> candidates = new LinkedHashSet<>(drafted.keySet());
        for (Map.Entry<String, Integer> entry : watchers.entrySet()) {
            if (entry.getValue() > 0) {
                candidates.add(entry.getKey());
            }
        }
        Comparator<String> priority = Comparator
                .<String>comparingInt(t -> drafted.getOrDefault(t, WATCHED_ONLY))
                .thenComparing(t -> -watchers.getOrDefault(t, 0))
                .thenComparing(t -> streaming.contains(t) ? 0 : 1)
                .thenComparing(Comparator.naturalOrder());
        List<String> ranked = new ArrayList<>(candidates);
        ranked.sort(priority);

        int limit = Math.max(0, Math.min(cap, ranked.size()));
        List<String> stream = List.copyOf(ranked.subList(0, limit));
        Set<String> chosen = new HashSet<>(stream);
        List<String> overflow = ranked.stream()
                .filter(t -> !chosen.contains(t) && watchers.getOrDefault(t, 0) > 0)
                .sorted(Comparator.<String>comparingInt(t -> -watchers.get(t)).thenComparing(Comparator.naturalOrder()))
                .toList();
        return new Plan(stream, overflow);
    }

    // What to send upstream to get from current to desired: unsubscribes first (they free slots),
    // then subscribes in the desired order. Tickers in both are left alone, never resubscribed.
    public record Diff(List<String> unsubscribe, List<String> subscribe) {

        public static Diff between(Collection<String> current, Collection<String> desired) {
            Set<String> want = new LinkedHashSet<>(desired);
            Set<String> have = new LinkedHashSet<>(current);
            List<String> unsubscribe = have.stream().filter(t -> !want.contains(t)).toList();
            List<String> subscribe = want.stream().filter(t -> !have.contains(t)).toList();
            return new Diff(unsubscribe, subscribe);
        }

        public boolean isEmpty() {
            return unsubscribe.isEmpty() && subscribe.isEmpty();
        }
    }
}
