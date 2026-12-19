package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.price.live.SubscriptionPlanner.Diff;
import com.alphadraft.skeleton.price.live.SubscriptionPlanner.Plan;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SubscriptionPlannerTest {

    @Test
    void draftedStocksComeFirstInSeasonAheadOfPreseasonAheadOfDrafting() {
        Map<String, Integer> drafted = Map.of(
                "XOM", SubscriptionPlanner.DRAFTING,
                "NVDA", SubscriptionPlanner.PRESEASON,
                "MSFT", SubscriptionPlanner.IN_SEASON,
                "AAPL", SubscriptionPlanner.IN_SEASON);

        Plan plan = SubscriptionPlanner.plan(drafted, Map.of(), List.of(), 50);

        assertEquals(List.of("AAPL", "MSFT", "NVDA", "XOM"), plan.stream());
        assertEquals(List.of(), plan.overflow());
    }

    @Test
    void watchedTickersFillTheRestMostWatchedFirst() {
        Map<String, Integer> drafted = Map.of("AAPL", SubscriptionPlanner.IN_SEASON);
        Map<String, Integer> watchers = Map.of("TSLA", 1, "GOOG", 3, "AMZN", 3, "AAPL", 2);

        Plan plan = SubscriptionPlanner.plan(drafted, watchers, List.of(), 50);

        // Drafted first, then by watchers (GOOG and AMZN tie at 3, so by name), then TSLA.
        assertEquals(List.of("AAPL", "AMZN", "GOOG", "TSLA"), plan.stream());
    }

    @Test
    void theBudgetCutsTheLowestPriorityAndWatchedLeftoversOverflowToRest() {
        Map<String, Integer> drafted = Map.of("AAPL", SubscriptionPlanner.IN_SEASON, "MSFT", SubscriptionPlanner.PRESEASON,
                "XOM", SubscriptionPlanner.DRAFTING);
        Map<String, Integer> watchers = Map.of("GOOG", 5, "TSLA", 1, "XOM", 2);

        Plan plan = SubscriptionPlanner.plan(drafted, watchers, List.of(), 2);

        assertEquals(List.of("AAPL", "MSFT"), plan.stream());
        // XOM is drafted but did not fit; being on a screen puts it in the overflow. Most-watched first.
        assertEquals(List.of("GOOG", "XOM", "TSLA"), plan.overflow());
    }

    @Test
    void draftedStocksNobodyIsWatchingDoNotOverflow() {
        Plan plan = SubscriptionPlanner.plan(Map.of("AAPL", 0, "MSFT", 0, "NVDA", 0), Map.of(), List.of(), 1);

        assertEquals(List.of("AAPL"), plan.stream());
        assertTrue(plan.overflow().isEmpty());
    }

    @Test
    void tiesKeepWhatIsAlreadyStreamingSoSymbolsDoNotFlap() {
        Map<String, Integer> watchers = Map.of("AAPL", 1, "MSFT", 1, "NVDA", 1);

        assertEquals(List.of("AAPL"), SubscriptionPlanner.plan(Map.of(), watchers, List.of(), 1).stream());
        assertEquals(List.of("NVDA"), SubscriptionPlanner.plan(Map.of(), watchers, List.of("NVDA"), 1).stream());
        // More watchers still win over already streaming.
        assertEquals(List.of("MSFT"),
                SubscriptionPlanner.plan(Map.of(), Map.of("AAPL", 1, "MSFT", 2, "NVDA", 1), List.of("NVDA"), 1).stream());
    }

    @Test
    void noBudgetStreamsNothing() {
        Plan plan = SubscriptionPlanner.plan(Map.of("AAPL", 0), Map.of("AAPL", 1), List.of(), 0);

        assertEquals(List.of(), plan.stream());
        assertEquals(List.of("AAPL"), plan.overflow());
    }

    @Test
    void theDiffUnsubscribesFirstAndNeverResubscribes() {
        Diff diff = Diff.between(List.of("AAPL", "MSFT", "NVDA"), List.of("MSFT", "TSLA", "NVDA", "GOOG"));

        assertEquals(List.of("AAPL"), diff.unsubscribe());
        assertEquals(List.of("TSLA", "GOOG"), diff.subscribe());
        assertTrue(Diff.between(List.of("AAPL"), List.of("AAPL")).isEmpty());
        assertEquals(List.of("AAPL"), Diff.between(List.of("AAPL"), List.of()).unsubscribe());
    }
}
