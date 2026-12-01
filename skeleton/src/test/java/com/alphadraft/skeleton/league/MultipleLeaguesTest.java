package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.profile.ProfileService;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

// Leagues run side by side: a player can be in several, and each league's teams, draft and
// standings stay its own.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:multiple-leagues-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
class MultipleLeaguesTest {

    private static final String PLAYER = "two-leagues@league.test";

    @Autowired LeagueService league;
    @Autowired DraftService draft;
    @Autowired SeasonService season;
    @Autowired TeamRepository teams;
    @Autowired DraftPickRepository picks;
    @Autowired ProfileService profiles;
    @Autowired UserRepository users;

    private int create(String name) {
        return league.create(new LeagueService.Settings(name, 6, null, "2026-12", 30, null)).getId();
    }

    private Team joinAndAccept(int id, String teamName) {
        league.join(id, PLAYER, teamName);
        Team team = teams.findByLeagueIdAndOwnerEmailIgnoreCase(id, PLAYER).orElseThrow();
        league.accept(id, team.getId());
        return team;
    }

    private void finishDraftByTimer(int id) {
        while (league.league(id).getStatus() == LeagueStatus.DRAFTING) {
            DraftPick turn = picks.findFirstByLeagueIdAndStockIdIsNullOrderByOverallAsc(id).orElseThrow();
            turn.setDeadline(Instant.now().minusSeconds(1));
            picks.save(turn);
            draft.autoPickExpired(id);
        }
    }

    @Test
    void aPlayerHasATeamInEachLeagueAndTheLeaguesStaySeparate() {
        users.save(new User(PLAYER, "hash", Role.PLAYER));
        int first = create("First League");
        int second = create("Second League");
        assertNotEquals(first, second);

        Team one = joinAndAccept(first, "First Team");
        Team two = joinAndAccept(second, "Second Team");
        assertNotEquals(one.getId(), two.getId());
        assertThrows(LeagueException.class, () -> league.join(first, PLAYER, "Again"),
                "one team per player in a league");

        draft.startDraft(first);
        assertEquals(LeagueStatus.DRAFTING, league.league(first).getStatus());
        assertEquals(LeagueStatus.REGISTRATION, league.league(second).getStatus(), "the other league has not started");
        finishDraftByTimer(first);
        draft.startDraft(second);
        finishDraftByTimer(second);

        for (int id : new int[] {first, second}) {
            Set<Long> leagueTeams = new HashSet<>(league.seatedTeams(id).stream().map(Team::getId).toList());
            assertEquals(6, leagueTeams.size());
            List<DraftPick> board = picks.findByLeagueIdOrderByOverallAsc(id);
            assertEquals(36, board.size());
            assertTrue(board.stream().allMatch(p -> leagueTeams.contains(p.getTeamId())), "picks only go to this league's teams");
            Set<String> tickers = new HashSet<>(board.stream().map(DraftPick::getTicker).toList());
            assertEquals(36, tickers.size(), "no stock is drafted twice in one league");
            assertTrue(season.standings(id).stream().allMatch(r -> leagueTeams.contains(r.teamId())));
        }

        var memberships = profiles.own(PLAYER).leagues();
        assertEquals(2, memberships.size());
        assertTrue(memberships.stream().anyMatch(m -> m.leagueName().equals("First League") && m.teamName().equals("First Team")));
        assertTrue(memberships.stream().anyMatch(m -> m.leagueName().equals("Second League") && m.teamName().equals("Second Team")));
    }

    @Test
    void aTeamFromAnotherLeagueCannotBeAccepted() {
        int first = create("Accept League A");
        int second = create("Accept League B");
        league.join(first, "cross@league.test", "Cross Team");
        long teamId = teams.findByLeagueIdAndOwnerEmailIgnoreCase(first, "cross@league.test").orElseThrow().getId();
        assertThrows(LeagueException.class, () -> league.accept(second, teamId));
    }

    @Test
    void anUnknownLeagueIsNotFound() {
        LeagueException e = assertThrows(LeagueException.class, () -> league.league(987654));
        assertEquals(404, e.getStatus().value());
    }
}
