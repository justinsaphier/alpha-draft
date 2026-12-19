package com.alphadraft.skeleton.league.insights;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.league.Scoring;
import com.alphadraft.skeleton.league.insights.LeagueHistory.Call;
import com.alphadraft.skeleton.league.insights.LeagueHistory.Drafted;
import com.alphadraft.skeleton.league.insights.LeagueHistory.Member;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

// The recap and power ranking arithmetic and wording, on small made-up leagues.
class InsightsMathTest {

    private static final Member ANTS = new Member(1, "Ants", "#111111", false, 11L, "Ann");
    private static final Member BEARS = new Member(2, "Bears", "#222222", false, 12L, "Ben");
    private static final Member CROW = new Member(3, "Crow", "#333333", false, 13L, "Cat");
    private static final Member ROBO = new Member(4, "Robo", "#444444", true, null, null);
    private static final List<Member> TEAMS = List.of(ANTS, BEARS, CROW, ROBO);

    private static Call call(Member team, String ticker, String direction, boolean levered, double returnPct) {
        return new Call(team.id(), ticker, ticker + " Inc.", direction, levered, returnPct,
                Scoring.points(returnPct / 100, direction, levered));
    }

    // One long call a team, worth the points given: what a month looks like when only totals matter.
    private static List<Call> month(double... points) {
        List<Call> out = new ArrayList<>();
        for (int i = 0; i < points.length; i++) {
            out.add(call(TEAMS.get(i), "T" + (i + 1), "LONG", false, points[i]));
        }
        return out;
    }

    @SafeVarargs
    private static LeagueHistory league(int seasonMonths, List<Call>... months) {
        List<String> labels = List.of("Jan 2027", "Feb 2027", "Mar 2027", "Apr 2027").subList(0, seasonMonths);
        List<Map<Long, Double>> points = new ArrayList<>();
        for (List<Call> calls : months) {
            Map<Long, Double> scores = new HashMap<>();
            TEAMS.forEach(team -> scores.put(team.id(), 0.0));
            calls.forEach(c -> scores.merge(c.teamId(), c.points(), Double::sum));
            points.add(scores);
        }
        return new LeagueHistory(TEAMS, labels, points, List.of(months), List.of(
                new Drafted(1, "EARLY", "Early Inc.", 1, 1), new Drafted(2, "LATE", "Late Inc.", 5, 18)));
    }

    private static List<String> lines(Recap recap) {
        return recap.headlines().stream().map(h -> h.line().text()).toList();
    }

    private static String line(Recap recap, Recap.Kind kind) {
        return recap.headlines().stream().filter(h -> h.kind() == kind).map(h -> h.line().text()).findFirst().orElse(null);
    }

    @Test
    void allPlayCountsEveryOtherTeamAndHalvesTies() {
        Map<Long, Double> month = Map.of(1L, 10.0, 2L, 5.0, 3L, 5.0, 4L, -1.0);
        assertEquals(new AllPlay(3, 0, 0), AllPlay.of(1, month));
        assertEquals(new AllPlay(1, 1, 1), AllPlay.of(2, month));
        assertEquals(0.5, AllPlay.of(2, month).share());
        assertEquals(0, AllPlay.NONE.share());
        assertEquals("1-1-1", PowerRankings.record(AllPlay.of(2, month)));
        assertEquals("3-0", PowerRankings.record(AllPlay.of(1, month)));
    }

    @Test
    void powerRankingsWeighTheSeasonTheLatestMonthAndAllPlay() {
        // Ants had one huge month; Bears were second in both, and lead the latest.
        LeagueHistory history = league(3, month(40, 10, 5, 0), month(-5, 8, 6, 2));
        List<PowerRankings.Row> rows = PowerRankings.of(history, 1, Arrays.asList(null, null));
        assertEquals(List.of("Bears", "Ants", "Crow", "Robo"), rows.stream().map(r -> r.team().name()).toList());
        PowerRankings.Row bears = rows.get(0);
        // Second of four on points (2/3), first in the month, and 5-1 against everybody.
        assertEquals(100 * (0.5 * 2 / 3 + 0.25 + 0.25 * 5 / 6), bears.score(), 1e-9);
        assertEquals(new AllPlay(5, 1, 0), bears.allPlay());
        assertEquals(1, bears.move());
        assertEquals(2, bears.standing());
        assertEquals(-1, rows.get(1).move());
        assertEquals(35, rows.get(1).seasonPoints(), 1e-9);
        assertTrue(rows.stream().allMatch(r -> !r.blurb().text().isBlank()));
        assertEquals(0, PowerRankings.of(history, 0, Arrays.asList(null, null)).get(0).move());
    }

    @Test
    void equalTeamsRankByTheirIdAndShareAScore() {
        List<PowerRankings.Row> rows = PowerRankings.of(league(2, month(3, 3, 3, 3)), 0, List.of(1.0));
        assertEquals(List.of(1L, 2L, 3L, 4L), rows.stream().map(r -> r.team().id()).toList());
        assertTrue(rows.stream().allMatch(r -> Math.abs(r.score() - 50) < 1e-9));
    }

    @Test
    void theMarketIsRankedAgainstTheSameTeams() {
        LeagueHistory history = league(3, month(40, 10, 5, 0), month(-5, 8, 6, 2));
        List<Double> market = List.of(7.0, 7.0);
        List<PowerRankings.Row> rows = PowerRankings.of(history, 1, market);
        PowerRankings.Benchmark ghost = PowerRankings.benchmark(history, 1, market, rows);
        assertEquals(14, ghost.seasonPoints(), 1e-9);
        assertEquals(new AllPlay(5, 3, 0), ghost.allPlay());
        assertEquals(2, ghost.after());
        assertNull(PowerRankings.benchmark(history, 1, Arrays.asList(null, 7.0), rows));
        // The second month can be unknown without spoiling a ranking up to the first.
        assertEquals(7, PowerRankings.benchmark(history, 0, Arrays.asList(7.0, null), rows).seasonPoints());
    }

    @Test
    void aRecapTellsTheMonthsStory() {
        LeagueHistory history = league(3, month(2, 10, 5, 0), List.of(
                call(ANTS, "EARLY", "LONG", true, 20), call(ANTS, "UP", "LONG", false, 5),
                call(BEARS, "DOWN", "SHORT", true, 15), call(BEARS, "LATE", "LONG", false, 4),
                call(CROW, "FELL", "SHORT", false, -12), call(CROW, "ROSE", "LONG", false, -2),
                call(ROBO, "FLAT", "LONG", true, 1)));
        Recap recap = Recap.of(history, 1, 7.0);

        assertEquals("Ants won Feb 2027 with +45.0, 35.0 ahead of Crow.", line(recap, Recap.Kind.WINNER));
        assertEquals("Ants took over first place from Bears on +47.0, with 1 month left.", line(recap, Recap.Kind.LEADER));
        assertEquals("2 of 4 teams beat the market, which scored +7.0 by holding everything long.", line(recap, Recap.Kind.MARKET));
        assertEquals("Call of the month: Ants went long on EARLY with the 2x (+20.0%) for +40.0.", line(recap, Recap.Kind.BEST_CALL));
        assertEquals("Ouch: Bears' short on DOWN, with the 2x, cost 30.0 points.", line(recap, Recap.Kind.WORST_CALL));
        assertEquals("Ants got all 2 calls right.", line(recap, Recap.Kind.SWEEP));
        assertEquals("1 of the league's 2 shorts paid off.", line(recap, Recap.Kind.SHORTS));
        assertEquals("Ants climbed 2 places to 1st.", line(recap, Recap.Kind.CLIMBER));
        assertEquals("Bears would have scored +34.0 by going long on everything, and scored -26.0 instead.",
                line(recap, Recap.Kind.REGRET));

        // Names carry what they link to, and the pieces add up to the sentence.
        List<Line.Part> parts = recap.headlines().get(3).line().parts();
        assertTrue(parts.contains(new Line.Part("Ants", 1L, null)) && parts.contains(new Line.Part("EARLY", null, "EARLY")));
        recap.headlines().forEach(h -> assertEquals(h.line().text(),
                String.join("", h.line().parts().stream().map(Line.Part::text).toList())));

        assertEquals(List.of("EARLY", "FELL", "UP"), recap.best().stream().map(Call::ticker).toList());
        assertEquals(List.of("DOWN", "ROSE"), recap.worst().stream().map(Call::ticker).toList());
        Recap.TeamMonth bears = recap.table().get(3);
        assertEquals(new Recap.TeamMonth(4, 2, -26, false, 1, 2, 4, -16, -3, bears.best(), bears.worst()), bears);
        assertEquals("LATE", bears.best().ticker());
        assertEquals("DOWN", bears.worst().ticker());
        assertNull(recap.table().get(0).worst());
    }

    @Test
    void stealsAreLatePicksThatPaidAndBustsEarlyPicksThatDidNot() {
        LeagueHistory history = league(3, List.of(call(ANTS, "EARLY", "LONG", false, -8), call(BEARS, "LATE", "LONG", true, 6)),
                // EARLY now belongs to another team: what it does there is not the drafter's doing.
                List.of(call(CROW, "EARLY", "LONG", true, 30), call(BEARS, "LATE", "SHORT", false, -1)));
        Recap.DraftWatch draft = Recap.of(history, 1, null).draft();
        assertEquals(new Recap.Value(2, "LATE", "Late Inc.", 5, 18, 13), draft.steal());
        assertEquals(new Recap.Value(1, "EARLY", "Early Inc.", 1, 1, -8), draft.bust());
        Recap.DraftWatch flat = Recap.of(league(1, month(1, 2, 3, 4)), 0, null).draft();
        assertNull(flat.steal());
        assertNull(flat.bust());
    }

    @Test
    void theFirstAndLastMonthsAndOddOnesReadRight() {
        Recap first = Recap.of(league(2, month(4, 4, 1, 0)), 0, null);
        assertEquals(List.of("Ants and Bears shared Jan 2027 on +4.0."), lines(first).subList(0, 1));
        assertNull(line(first, Recap.Kind.LEADER));
        assertNull(line(first, Recap.Kind.MARKET));
        assertNull(first.market());
        assertNull(first.table().get(0).beatMarket());
        assertEquals(List.of(1, 1, 3, 4), first.table().stream().map(Recap.TeamMonth::rank).toList());

        Recap last = Recap.of(league(2, month(4, 2, 1, 0), month(-1, -2, -3, -4)), 1, -5.0);
        assertEquals("Nobody made points in Feb 2027. Ants lost the least, at -1.0.", line(last, Recap.Kind.WINNER));
        assertEquals("Ants won the league on +3.0, 3.0 ahead of Bears.", line(last, Recap.Kind.TITLE));
        assertTrue(line(last, Recap.Kind.MARKET).startsWith("Every team beat the market"));
        assertTrue(last.best().isEmpty());

        Recap level = Recap.of(league(1, month(0, 0, 0, 0)), 0, 1.0);
        assertEquals(List.of("Nobody could be separated in Jan 2027: every team scored +0.0.",
                "Nobody beat the market, which scored +1.0 by holding everything long."), lines(level));
    }

    @Test
    void theMatchupPrefersPlayersWhenTheyWereClose() {
        // Crow and Robo are closest, but Ants and Bears are close enough and both have owners.
        Recap.Matchup people = Recap.of(league(1, month(20, 17, 3, 2.5)), 0, null).matchup();
        assertEquals(1, people.winner().teamId());
        assertEquals(2, people.loser().teamId());
        assertEquals(3, people.gap(), 1e-9);
        Recap.Matchup anyone = Recap.of(league(1, month(40, 20, 3, 2.5)), 0, null).matchup();
        assertEquals(4, anyone.loser().teamId());
    }

    @Test
    void wordsAreSpelledRight() {
        assertEquals(List.of("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st"),
                List.of(1, 2, 3, 4, 11, 12, 13, 21).stream().map(Line::ordinal).toList());
        assertEquals("+0.0", Line.points(-0.04));
        assertEquals("-0.1", Line.points(-0.06));
        assertEquals("'s", Line.possessive(CROW));
        assertEquals("A, B and C", PowerRankings.join(List.of("A", "B", "C")));
    }
}
