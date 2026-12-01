package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

// Deleting a league clears everything it built, leaves the other leagues alone, and only happens when
// the admin types the league's exact name.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:league-deletion-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
class LeagueDeletionTest {

    @Autowired LeagueService league;
    @Autowired LeagueDeletionService deletion;
    @Autowired LeagueRepository leagues;
    @Autowired TeamRepository teams;
    @Autowired DraftService draft;
    @Autowired DraftPickRepository picks;

    private int create(String name) {
        return league.create(new LeagueService.Settings(name, 6, null, "2026-12", 60, null)).getId();
    }

    @Test
    void theLeagueNameMustBeTypedToDeleteIt() {
        int id = create("Keep Me");
        assertThrows(LeagueException.class, () -> deletion.delete(id, "keep me"));
        assertThrows(LeagueException.class, () -> deletion.delete(id, null));
        assertEquals("Keep Me", league.league(id).getName());
    }

    @Test
    void deletingALeagueClearsItAndLeavesTheOthers() {
        int doomed = create("Doomed League");
        int kept = create("Kept League");
        for (int id : new int[] {doomed, kept}) {
            league.join(id, "delete-player@league.test", "Team " + id);
            league.accept(id, teams.findByLeagueIdAndOwnerEmailIgnoreCase(id, "delete-player@league.test").orElseThrow().getId());
        }
        draft.startDraft(doomed);
        assertFalse(picks.findByLeagueIdOrderByOverallAsc(doomed).isEmpty());

        deletion.delete(doomed, "Doomed League");

        assertFalse(leagues.existsById(doomed));
        assertTrue(teams.findByLeagueId(doomed).isEmpty());
        assertTrue(picks.findByLeagueIdOrderByOverallAsc(doomed).isEmpty());
        assertTrue(league.recentAudit(doomed).isEmpty());
        assertThrows(LeagueException.class, () -> league.league(doomed));

        assertEquals(1, teams.findByLeagueId(kept).size(), "the other league keeps its player");
        assertEquals("Kept League", league.league(kept).getName());
    }
}
