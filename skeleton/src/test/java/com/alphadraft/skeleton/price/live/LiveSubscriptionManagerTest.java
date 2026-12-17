package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.alphadraft.skeleton.league.DraftPick;
import com.alphadraft.skeleton.league.DraftPickRepository;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueRepository;
import com.alphadraft.skeleton.league.LeagueStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Which tickers get the feed's symbols, from real-shaped league data.
class LiveSubscriptionManagerTest {

    private static Instant newYork(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(MarketSession.NEW_YORK).toInstant();
    }

    // Records every watch list it is given.
    private static final class RecordingSource extends NoLiveQuoteSource {
        final List<List<String>> streamed = new ArrayList<>();
        final List<List<String>> screens = new ArrayList<>();
        int max = 50;

        @Override
        public int maxSymbols() {
            return max;
        }

        @Override
        public void subscribe(List<String> tickers) {
            streamed.add(tickers);
        }

        @Override
        public void onScreens(List<String> tickers) {
            screens.add(tickers);
        }

        List<String> lastStreamed() {
            return streamed.isEmpty() ? List.of() : streamed.get(streamed.size() - 1);
        }

        List<String> lastScreens() {
            return screens.isEmpty() ? List.of() : screens.get(screens.size() - 1);
        }
    }

    private final MutableClock clock = new MutableClock(newYork("2026-12-17T11:00"));
    private final ManualScheduler scheduler = new ManualScheduler(clock);
    private final RecordingSource source = new RecordingSource();
    private final LivePriceService prices = new LivePriceService(source,
            new StoredCloses().close("GOOG", "2026-12-16", "175.0000").book(), scheduler, clock);
    private final LeagueRepository leagues = mock(LeagueRepository.class);
    private final DraftPickRepository picks = mock(DraftPickRepository.class);

    private static League league(int id, LeagueStatus status) {
        League league = mock(League.class);
        when(league.getId()).thenReturn(id);
        when(league.getStatus()).thenReturn(status);
        return league;
    }

    private static List<DraftPick> drafted(int leagueId, String... tickers) {
        List<DraftPick> out = new ArrayList<>();
        int overall = 1;
        for (String ticker : tickers) {
            DraftPick pick = new DraftPick(leagueId, overall, 1, 1L, overall);
            if (ticker != null) {
                pick.make(overall, ticker, Instant.EPOCH);
            }
            out.add(pick);
            overall++;
        }
        return out;
    }

    @BeforeEach
    void leagues() {
        List<League> all = List.of(
                league(1, LeagueStatus.IN_SEASON),
                league(2, LeagueStatus.PRESEASON),
                league(3, LeagueStatus.REGISTRATION),
                league(4, LeagueStatus.COMPLETE),
                league(5, LeagueStatus.DRAFTING));
        when(leagues.findAll()).thenReturn(all);
        when(picks.findByLeagueIdOrderByOverallAsc(1)).thenReturn(drafted(1, "MSFT", "AAPL"));
        when(picks.findByLeagueIdOrderByOverallAsc(2)).thenReturn(drafted(2, "NVDA", "aapl"));
        when(picks.findByLeagueIdOrderByOverallAsc(3)).thenReturn(drafted(3, "XOM"));
        when(picks.findByLeagueIdOrderByOverallAsc(4)).thenReturn(drafted(4, "TSLA"));
        when(picks.findByLeagueIdOrderByOverallAsc(5)).thenReturn(drafted(5, "AMD", null));
    }

    private LiveSubscriptionManager manager(int maxSymbols) {
        return new LiveSubscriptionManager(source, prices, leagues, picks, scheduler, clock, maxSymbols);
    }

    @Test
    void streamsDraftedStocksOfActiveLeaguesInSeasonFirst() {
        LiveSubscriptionManager manager = manager(50);

        manager.refreshDrafted();

        assertEquals(List.of("AAPL", "MSFT", "NVDA", "AMD"), source.lastStreamed());
        assertTrue(manager.isDrafted("AAPL"));
        assertFalse(manager.isDrafted("XOM"));
        assertFalse(manager.isDrafted("TSLA"));
    }

    @Test
    void openStreamsAddTheirTickersMostWatchedFirst() {
        LiveSubscriptionManager manager = manager(50);
        manager.refreshDrafted();

        manager.streamOpened(1, List.of("GOOG", "MSFT"));
        manager.streamOpened(2, List.of("AMZN", "GOOG"));

        assertEquals(List.of("MSFT", "AAPL", "NVDA", "AMD", "GOOG", "AMZN"), source.lastStreamed());
        assertEquals(List.of("GOOG", "AMZN", "MSFT"), source.lastScreens());

        manager.streamClosed(2);
        assertEquals(List.of("MSFT", "AAPL", "NVDA", "AMD", "GOOG"), source.lastStreamed());
        assertEquals(List.of("GOOG", "MSFT"), source.lastScreens());
    }

    @Test
    void theBudgetIsTheSmallerOfTheSettingAndTheSource() {
        source.max = 3;
        LiveSubscriptionManager manager = manager(50);
        manager.refreshDrafted();
        manager.streamOpened(1, List.of("GOOG"));

        assertEquals(List.of("AAPL", "MSFT", "NVDA"), source.lastStreamed());
        // GOOG did not fit, but it is on a screen, so the source can refresh it another way.
        assertEquals(List.of("GOOG"), source.lastScreens());

        // The app.live.max-symbols setting caps it the same way.
        RecordingSource roomy = new RecordingSource();
        new LiveSubscriptionManager(roomy, prices, leagues, picks, scheduler, clock, 2).refreshDrafted();
        assertEquals(List.of("AAPL", "MSFT"), roomy.lastStreamed());
    }

    @Test
    void aPollCountsForTenSecondsAndThenItsTickersAreDroppedAndForgotten() {
        LiveSubscriptionManager manager = manager(50);
        manager.refreshDrafted();
        manager.polled("ann@example.com|tab-1", List.of("GOOG"));
        assertTrue(source.lastStreamed().contains("GOOG"));
        prices.onTrade("GOOG", new BigDecimal("176.10"), clock.instant());
        assertTrue(prices.latest("GOOG").orElseThrow().live());

        // Polling the same tickers again changes nothing.
        int plans = source.streamed.size();
        manager.polled("ann@example.com|tab-1", List.of("GOOG"));
        assertEquals(plans, source.streamed.size());

        clock.advance(Duration.ofSeconds(11));
        manager.recompute();

        assertFalse(source.lastStreamed().contains("GOOG"));
        assertFalse(prices.latest("GOOG").orElseThrow().live());
    }

    @Test
    void onlyChangesAreSentToTheSource() {
        LiveSubscriptionManager manager = manager(50);
        manager.refreshDrafted();
        int plans = source.streamed.size();

        manager.recompute();
        manager.recompute();
        manager.streamOpened(1, List.of("MSFT"));

        // MSFT moves ahead of AAPL (it has a watcher): one new plan, the earlier recomputes sent nothing.
        assertEquals(plans + 1, source.streamed.size());
    }

    @Test
    void aFailedDatabaseReadKeepsTheDraftedStocksItHad() {
        LiveSubscriptionManager manager = manager(50);
        manager.refreshDrafted();
        when(leagues.findAll()).thenThrow(new IllegalStateException("database asleep"));

        manager.refreshDrafted();

        assertTrue(manager.isDrafted("AAPL"));
        assertEquals(List.of("AAPL", "MSFT", "NVDA", "AMD"), source.lastStreamed());
    }

    @Test
    void startReadsTheDraftNowAndAgainEveryMinute() {
        LiveSubscriptionManager manager = manager(50);
        manager.start();
        scheduler.runDue();
        verify(leagues, times(1)).findAll();

        scheduler.advance(Duration.ofSeconds(61));
        verify(leagues, times(2)).findAll();
        assertEquals(List.of("AAPL", "MSFT", "NVDA", "AMD"), source.lastStreamed());
    }
}
