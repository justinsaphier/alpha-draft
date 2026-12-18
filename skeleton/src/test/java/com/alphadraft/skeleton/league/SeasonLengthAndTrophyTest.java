package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.profile.ProfileService;
import com.alphadraft.skeleton.repository.DailyPriceJpaRepository;
import com.alphadraft.skeleton.repository.StockRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// The admin sets how many months a season runs, and the winner of a finished season gets a trophy.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:season-length-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
class SeasonLengthAndTrophyTest {

    @Autowired LeagueService league;
    @Autowired DraftService draft;
    @Autowired SeasonService season;
    @Autowired CallService calls;
    @Autowired TeamRepository teams;
    @Autowired DraftPickRepository picks;
    @Autowired TrophyRepository trophies;
    @Autowired StockRepository stocks;
    @Autowired DailyPriceJpaRepository dailyPrices;
    @Autowired ProfileService profiles;
    @Autowired UserRepository users;
    @MockitoBean Notifier notifier;

    // Each test sets its own prices; the latest close must not come from another test.
    @BeforeEach
    void clearPrices() {
        dailyPrices.deleteAll();
    }

    private void priceEveryStock(LocalDate date, String close) {
        dailyPrices.saveAll(stocks.findAll().stream()
                .map(s -> new DailyPrice(s.getId(), date, new BigDecimal(close), "twelvedata"))
                .toList());
    }

    // A league with one player and five bots, drafted and ready for its season.
    private int draftedLeague(String name, String player, Integer seasonMonths) {
        int id = league.create(new LeagueService.Settings(name, 6, null, "2026-12", 30, seasonMonths)).getId();
        league.join(id, player, name + " Team");
        league.accept(id, teams.findByLeagueIdAndOwnerEmailIgnoreCase(id, player).orElseThrow().getId());
        draft.startDraft(id);
        while (league.league(id).getStatus() == LeagueStatus.DRAFTING) {
            DraftPick turn = picks.findFirstByLeagueIdAndStockIdIsNullOrderByOverallAsc(id).orElseThrow();
            turn.setDeadline(Instant.now().minusSeconds(1));
            picks.save(turn);
            draft.autoPickExpired(id);
        }
        return id;
    }

    @Test
    void aNewLeagueRunsThreeMonthsUnlessTheAdminSaysOtherwise() {
        int standard = league.create(new LeagueService.Settings("Standard", 6, null, "2026-12", 30, null)).getId();
        int longer = league.create(new LeagueService.Settings("Longer", 6, null, "2026-12", 30, 6)).getId();
        assertEquals(3, league.league(standard).getSeasonMonths());
        assertEquals(6, league.league(longer).getSeasonMonths());
        assertEquals(6, CallService.labels(league.league(longer)).size());
        assertEquals("May 2027", CallService.labels(league.league(longer)).get(5));
        assertThrows(LeagueException.class,
                () -> league.create(new LeagueService.Settings("Too long", 6, null, "2026-12", 30, 13)));
        assertThrows(LeagueException.class,
                () -> league.create(new LeagueService.Settings("Too short", 6, null, "2026-12", 30, 0)));
    }

    @Test
    void theSeasonLengthCanChangeUntilTheSeasonIsOverButNeverCutsALiveMonth() {
        int id = draftedLeague("Length League", "length@league.test", 3);
        priceEveryStock(LocalDate.of(2026, 11, 16), "100");

        league.changeSeasonLength(id, 5); // pre-season: anything from 1 to 12
        assertEquals(5, league.league(id).getSeasonMonths());

        season.startSeason(id);
        priceEveryStock(LocalDate.of(2026, 12, 31), "100");
        season.finalizeMonth(id);
        assertEquals(1, league.league(id).getCurrentMonth());

        assertThrows(LeagueException.class, () -> league.changeSeasonLength(id, 1), "month 2 is already live");
        league.changeSeasonLength(id, 2); // shortened: the live month is now the last
        priceEveryStock(LocalDate.of(2027, 1, 31), "100");
        season.finalizeMonth(id);
        assertEquals(LeagueStatus.COMPLETE, league.league(id).getStatus());
        assertEquals(2, season.standings(id).get(0).monthly().size());

        assertThrows(LeagueException.class, () -> league.changeSeasonLength(id, 4), "a finished season is final");
    }

    @Test
    void theFirstMonthCanChangeUntilTheSeasonStarts() {
        int id = draftedLeague("First Month League", "first-month@league.test", 3);
        assertEquals(LeagueStatus.PRESEASON, league.league(id).getStatus());

        league.changeFirstMonth(id, "2027-03"); // after the draft, before the season
        assertEquals("Mar 2027", CallService.labels(league.league(id)).get(0));
        assertThrows(LeagueException.class, () -> league.changeFirstMonth(id, "March"));

        priceEveryStock(LocalDate.of(2027, 2, 26), "100");
        season.startSeason(id);
        assertThrows(LeagueException.class, () -> league.changeFirstMonth(id, "2027-04"), "fixed once the season starts");
    }

    @Test
    void theWinnerOfAFinishedSeasonGetsATrophyThatFollowsPriceCorrections() {
        String player = "champion@league.test";
        users.save(new User(player, "hash", Role.PLAYER));
        int id = draftedLeague("Trophy League", player, 1);
        Team team = teams.findByLeagueIdAndOwnerEmailIgnoreCase(id, player).orElseThrow();
        priceEveryStock(LocalDate.of(2026, 11, 16), "100");
        season.startSeason(id);

        // The player is long on every stock (the default) and every stock gains 10%: the best possible month.
        priceEveryStock(LocalDate.of(2026, 12, 31), "110");
        season.finalizeMonth(id);
        assertEquals(LeagueStatus.COMPLETE, league.league(id).getStatus(), "a one-month season ends after one month");

        Trophy trophy = trophies.findByLeagueId(id).orElseThrow();
        assertEquals(player, trophy.getOwnerEmail());
        assertEquals("Trophy League", trophy.getLeagueName());
        assertEquals(70.0, trophy.getPoints(), 1e-6);
        verify(notifier).send(eq(player), contains("You won Trophy League"), anyString());

        var profile = profiles.own(player);
        assertEquals(1, profile.trophyCount());
        assertEquals(team.getId(), profile.trophies().get(0).teamId());
        assertEquals(1, profile.leagues().get(0).rank());
        assertEquals(6, profile.leagues().get(0).teams());
        assertEquals(1, profile.career().leaguesPlayed());
        assertEquals(1, profile.career().championships());
        assertEquals(1, profile.career().bestFinish());
        assertEquals(6, profile.career().bestFinishTeams());
        assertEquals(70.0, profile.career().totalPoints(), 1e-6);
        assertTrue(profiles.trophyTable().stream().anyMatch(r -> r.userId() == profile.id() && r.wins() == 1));

        // A correction after the season sinks the player's 2x stock: a bot now finishes first, so no trophy.
        String levered = calls.picksFor(team.getId(), 0).stream().filter(CallPick::isLevered).findFirst().orElseThrow().getTicker();
        season.overridePrice(id, levered, 0, new BigDecimal("10"));
        assertTrue(trophies.findByLeagueId(id).isEmpty());

        // Undoing the correction gives the trophy back.
        season.clearOverride(id, levered, 0);
        assertEquals(player, trophies.findByLeagueId(id).orElseThrow().getOwnerEmail());
    }
}
