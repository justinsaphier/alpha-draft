package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

// Scoring around trades and pickups: finished months never change, the live month is scored on the
// rosters it locked with, and the new rosters count from the next month, prices included.
class RosterIntegrityTest extends MovesTestBase {

    @Autowired JdbcTemplate jdbc;
    @Autowired RosterBackfill backfill;
    @Autowired LeagueDeletionService deletion;

    private SeasonService.StandingRow row(Team team) {
        return season.standings(id).stream().filter(r -> r.teamId() == team.getId()).findFirst().orElseThrow();
    }

    // Every stock moves by its own amount, so a score says exactly which stocks were in it.
    private Map<String, String> spread(int seed) {
        Map<String, String> out = new HashMap<>();
        stocks.findAll().forEach(s -> out.put(s.getTicker(), String.valueOf(80 + (s.getId() * 7 + seed) % 41)));
        return out;
    }

    private static double ret(Map<String, String> start, Map<String, String> end, String ticker) {
        return Double.parseDouble(end.get(ticker)) / Double.parseDouble(start.get(ticker)) - 1;
    }

    private List<String> board() {
        return picks.findByLeagueIdOrderByOverallAsc(id).stream()
                .map(p -> p.getOverall() + ":" + p.getTeamId() + ":" + p.getTicker()).toList();
    }

    @Test
    void aTradeAndAPickupLeavePastAndLiveMonthsAloneAndCountFromTheNext() {
        List<String> drafted = board();
        saveCalls(ALICE, 0, held(alice, 1), held(alice, 2));
        startSeason();
        Map<String, String> jan = spread(3);
        prices(LocalDate.of(2027, 1, 29), jan);
        clock.set("2027-02-02T01:00:00Z");
        season.finalizeMonth(id);
        double aliceJanuary = row(alice).monthly().get(0);
        double bobJanuary = row(bob).monthly().get(0);
        Double aliceLive = row(alice).live();

        // In February: Alice and Bob swap their spot 1 stocks, and Alice swaps spot 3 for a free agent.
        String aliceOld = held(alice, 1);
        String bobOld = held(bob, 1);
        String dropped = held(alice, 3);
        String added = free(3, 0);
        clock.set("2027-02-10T15:00:00Z");
        trades.accept(id, offer(alice, bob, 1).getId(), bob);
        freeAgents.add(id, alice, added, dropped);

        assertEquals(aliceJanuary, row(alice).monthly().get(0));
        assertEquals(bobJanuary, row(bob).monthly().get(0));
        assertEquals(aliceLive, row(alice).live());
        assertTrue(rosterIn(alice, 1).containsAll(List.of(aliceOld, dropped)), "February keeps the old roster");
        assertTrue(rosterIn(alice, 2).containsAll(List.of(bobOld, added)), "March has the new one");
        assertEquals(6, season.liveBreakdown(id, alice.getId()).size());
        // The stock list shows this month's owners, and the pickup as already taken.
        Map<String, Long> owners = new HashMap<>();
        calls.owners(id).forEach(slot -> owners.put(slot.getTicker(), slot.getTeamId()));
        assertEquals(alice.getId(), owners.get(aliceOld));
        assertEquals(alice.getId(), owners.get(dropped));
        assertEquals(alice.getId(), owners.get(added));

        // February closes: Alice is still scored on the stocks she had when it locked.
        Map<String, String> feb = spread(11);
        prices(LocalDate.of(2027, 2, 26), feb);
        clock.set("2027-03-02T01:00:00Z");
        double expected = 0;
        for (CallPick pick : callPicks.findByTeamIdAndMonthIndex(alice.getId(), 1)) {
            expected += Scoring.points(ret(jan, feb, pick.getTicker()), pick.getDirection(), pick.isLevered());
        }
        season.finalizeMonth(id);
        assertEquals(expected, row(alice).monthly().get(1), 1e-9);
        assertNotNull(snapshots.findByLeagueIdAndStockIdAndMonthIndex(id, stockId(added), 1).orElseThrow().effective(),
                "the pickup has the price its first month starts from");

        // March is scored on the new stocks, with the calls of the ones they replaced.
        Map<String, String> mar = spread(29);
        prices(LocalDate.of(2027, 3, 31), mar);
        clock.set("2027-04-02T01:00:00Z");
        season.finalizeMonth(id);
        List<CallPick> march = callPicks.findByTeamIdAndMonthIndex(alice.getId(), 2);
        assertEquals(6, march.size());
        assertEquals(1, march.stream().filter(CallPick::isLevered).count());
        assertTrue(call(alice, 2, bobOld).isLevered(), "the 2x stayed on the spot");
        double marchPoints = 0;
        for (CallPick pick : march) {
            marchPoints += Scoring.points(ret(feb, mar, pick.getTicker()), pick.getDirection(), pick.isLevered());
        }
        assertEquals(marchPoints, row(alice).monthly().get(2), 1e-9);

        assertEquals(aliceJanuary, row(alice).monthly().get(0));
        assertEquals(bobJanuary, row(bob).monthly().get(0));
        assertEquals(drafted, board(), "the draft board is history");
    }

    // A league from before rosters were stored scores the same before, during and after the backfill.
    @Test
    void anOlderLeagueIsBackfilledWithoutChangingItsScores() {
        startSeason();
        prices(LocalDate.of(2027, 1, 29), spread(5));
        clock.set("2027-02-02T01:00:00Z");
        season.finalizeMonth(id);
        List<SeasonService.StandingRow> stored = season.standings(id);
        List<String> aliceRoster = calls.rosterTickers(alice.getId());

        jdbc.update("delete from league_roster_slots where league_id = ?", id);
        assertEquals(stored, season.standings(id));
        assertEquals(aliceRoster, calls.rosterTickers(alice.getId()));

        backfill.run();
        assertEquals(36, jdbc.queryForObject("select count(*) from league_roster_slots where league_id = ?", Integer.class, id));
        backfill.run();
        assertEquals(36, jdbc.queryForObject("select count(*) from league_roster_slots where league_id = ?", Integer.class, id));
        assertEquals(stored, season.standings(id));

        trades.accept(id, offer(alice, bob, 2).getId(), bob);
        assertEquals(stored, season.standings(id));
    }

    // Before the season there is no locked month yet, so a move counts from the first one.
    @Test
    void aPreseasonMoveCountsFromTheFirstMonth() {
        String added = free(4, 0);
        freeAgents.add(id, alice, added, held(alice, 4));
        assertTrue(calls.rosterTickers(alice.getId()).contains(added));
        startSeason();
        assertNotNull(snapshots.findByLeagueIdAndStockIdAndMonthIndex(id, stockId(added), -1).orElseThrow().effective());
        assertEquals(6, callPicks.findByTeamIdAndMonthIndex(alice.getId(), 0).size());
        assertTrue(callPicks.findByTeamIdAndMonthIndex(alice.getId(), 0).stream().anyMatch(p -> p.getTicker().equals(added)));
    }

    @Test
    void savingCallsUsesTheRosterOfThatMonth() {
        startSeason();
        String mine = held(alice, 1);
        String theirs = held(bob, 1);
        trades.accept(id, offer(alice, bob, 1).getId(), bob);

        assertTrue(calls.viewOwn(id, ALICE, 1).picks().stream().anyMatch(p -> p.ticker().equals(theirs)));
        assertFalse(calls.viewOwn(id, ALICE, 1).submitted(), "a sheet opened by a trade is not a submitted one");
        saveCalls(ALICE, 1, theirs, theirs);
        assertEquals(CallService.SHORT, call(alice, 1, theirs).getDirection());
        assertEquals(6, callPicks.findByTeamIdAndMonthIndex(alice.getId(), 1).size());
        refused(400, "not on your roster", () -> calls.save(id, ALICE, 1,
                calls.viewOwn(id, ALICE, 1).picks().stream().collect(java.util.stream.Collectors.toMap(
                        CallService.CallRow::ticker, CallService.CallRow::direction)), mine));
    }

    @Test
    void aMonthCannotBeClosedTwiceByRequestsThatArriveTogether() throws Exception {
        startSeason();
        prices(LocalDate.of(2027, 1, 29), Map.of());
        List<String> outcomes = together(() -> season.finalizeMonth(id), () -> season.finalizeMonth(id));
        // Either the second waited and was told, or it came later and closed the next month on purpose.
        long closed = outcomes.stream().filter("ok"::equals).count();
        assertEquals(closed, current().getCurrentMonth());
    }

    @Test
    void deletingALeagueClearsItsMoves() {
        trades.accept(id, offer(alice, bob, 1).getId(), bob);
        freeAgents.add(id, alice, free(2, 0), held(alice, 2));
        settings.update(id, true, false, 2);

        deletion.delete(id, "Moves League");

        for (String table : List.of("league_roster_slots", "league_trades", "league_transactions", "league_trade_settings")) {
            assertEquals(0, jdbc.queryForObject("select count(*) from " + table + " where league_id = ?", Integer.class, id), table);
        }
    }

    static List<String> together(Runnable... actions) throws Exception {
        var start = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(actions.length);
        try {
            List<java.util.concurrent.Future<String>> results = java.util.Arrays.stream(actions).map(action -> pool.submit(() -> {
                start.await();
                try {
                    action.run();
                    return "ok";
                } catch (LeagueException e) {
                    return e.getMessage();
                }
            })).toList();
            start.countDown();
            List<String> out = new java.util.ArrayList<>();
            for (var result : results) {
                out.add(result.get());
            }
            return out;
        } finally {
            pool.shutdownNow();
        }
    }
}
