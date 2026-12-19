package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

// The feed's sentences, and which words in them become links. [1] marks a team's id, {X} a ticker.
class ActivityLineTest {

    private final List<Team> teams = List.of(team(1, "Hedge Hogs"), team(2, "Hedge Hogs Two"), team(3, "Swap to Win for Fun"));

    private static Team team(long id, String name) {
        Team team = new Team(1, name, "#123456", null, TeamStatus.ACCEPTED, false, Instant.EPOCH);
        ReflectionTestUtils.setField(team, "id", id);
        return team;
    }

    private String shown(String action, String detail, boolean manager) {
        return ActivityLine.of(action, detail, teams, manager).parts().stream()
                .map(part -> part.teamId() != null ? "[" + part.teamId() + "]" : part.ticker() != null ? "{" + part.ticker() + "}" : part.text())
                .collect(Collectors.joining());
    }

    private String shown(String action, String detail) {
        return shown(action, detail, false);
    }

    @Test
    void linksTeamsAndTickers() {
        assertEquals("[1] drafted {BRK.B} in round 2", shown("PICK", "Hedge Hogs drafted BRK.B in round 2"));
        assertEquals("[2] drafted {V} in round 1", shown("PICK", "Hedge Hogs Two (bot) drafted V in round 1"));
        assertEquals("Time ran out, so {V} was drafted for [1] in round 1 (queue)",
                shown("PICK", "Timer ran out: V drafted for Hedge Hogs in round 1 (queue)"));
        assertEquals("[3] traded {V} + {T} to [1] for {MA} + {VZ}, from Jan 2027",
                shown("TRADE", "Swap to Win for Fun traded V + T to Hedge Hogs for MA + VZ, from Jan 2027"));
        assertEquals("[1] added {CVX} off waivers, from Jan 2027", shown("ADD", "Hedge Hogs added CVX off waivers, from Jan 2027"));
        assertEquals("[1] dropped {APD}, from Jan 2027", shown("DROP", "Hedge Hogs dropped APD, from Jan 2027"));
        assertEquals("[1] locked in their Jan 2027 calls", shown("CALLS", "Hedge Hogs confirmed Jan 2027 calls"));
    }

    @Test
    void theLongestTeamNameWins() {
        assertEquals("[2] joined the league", shown("JOIN", "Hedge Hogs Two joined the league"));
        assertEquals("[1] won the league with +3.1 points", shown("TROPHY", "Hedge Hogs won the league with +3.1 points"));
    }

    @Test
    void aTeamRenamedSinceStaysPlainText() {
        assertEquals("Old Name drafted {V} in round 2", shown("PICK", "Old Name drafted V in round 2"));
        assertEquals("Old Name is now called [1]", shown("SETTINGS", "Old Name is now called Hedge Hogs"));
    }

    @Test
    void settingsReadLikeASentence() {
        assertEquals("The commissioner updated the league's settings",
                shown("SETTINGS", "League \"X\": 8 teams, 90 seconds a pick, draft at 2026-12-19T01:00:00Z, a 3-month season from 2027-01"));
        assertEquals("[1] is now the commissioner", shown("SETTINGS", "Hedge Hogs is now the commissioner"));
    }

    @Test
    void onlyManagersSeeACorrectedPrice() {
        String detail = "AAPL Dec 2026 close set by hand to $10.00";
        assertEquals("The commissioner corrected a closing price", shown("OVERRIDE", detail));
        assertEquals(detail, shown("OVERRIDE", detail, true));
    }

    @Test
    void whatItDoesNotKnowIsShownAsWritten() {
        assertEquals("[1] did something new", shown("SOMETHING", "Hedge Hogs did something new"));
        assertEquals("Drafted oddly", shown("PICK", "Drafted oddly"));
        assertEquals("", shown("TRADE", ""));
    }

    @Test
    void theActorAndTheMonthAreNamed() {
        assertEquals(1, ActivityLine.of("JOIN", "Hedge Hogs joined the league", teams, false).actor().getId());
        assertNull(ActivityLine.of("PICK", "Timer ran out: V drafted for Hedge Hogs in round 1", teams, false).actor());
        assertEquals("Nov 2026", ActivityLine.of("SCORE", "Nov 2026 is final. Dec 2026 is live.", teams, false).month());
    }
}
