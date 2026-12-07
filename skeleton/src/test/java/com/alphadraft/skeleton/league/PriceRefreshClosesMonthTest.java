package com.alphadraft.skeleton.league;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

import com.alphadraft.skeleton.price.PriceRefreshFinished;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.Test;

// When the closing prices come in, each in-season league is checked for a month to close.
class PriceRefreshClosesMonthTest {

    @Test
    void finishedPriceRefreshChecksEveryInSeasonLeague() {
        LeagueService leagues = mock(LeagueService.class);
        SeasonService season = mock(SeasonService.class);
        League live = mock(League.class);
        when(live.getId()).thenReturn(7);
        when(live.getStatus()).thenReturn(LeagueStatus.IN_SEASON);
        League drafting = mock(League.class);
        when(drafting.getId()).thenReturn(8);
        when(drafting.getStatus()).thenReturn(LeagueStatus.DRAFTING);
        when(leagues.all()).thenReturn(List.of(live, drafting));

        new LeagueScheduler(leagues, mock(DraftService.class), season, Clock.systemUTC())
                .onPricesRefreshed(new PriceRefreshFinished(503));

        verify(season).finalizeIfDue(eq(7), any());
        verify(season, never()).finalizeIfDue(eq(8), any());
    }
}
