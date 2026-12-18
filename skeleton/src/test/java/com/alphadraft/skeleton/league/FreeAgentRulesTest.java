package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

// Adding and dropping: same spot, one add a month, waivers for dropped stocks, and who wins a claim.
class FreeAgentRulesTest extends MovesTestBase {

    @Test
    void aPickupReplacesTheSameSpotAndTakesOverItsCall() {
        startSeason();
        String dropped = held(alice, 3);
        String added = free(3, 2);
        saveCalls(ALICE, 1, dropped, dropped);
        freeAgents.add(id, alice, added, dropped);

        assertEquals(added, held(alice, 3));
        assertTrue(rosterIn(alice, 0).contains(dropped));
        assertEquals(CallService.SHORT, call(alice, 1, added).getDirection());
        assertTrue(call(alice, 1, added).isLevered());
        List<String> log = league.recentAudit(id).stream().map(a -> a.getAction() + " " + a.getDetail()).toList();
        assertTrue(log.contains("ADD alice added " + added + ", from Feb 2027"));
        assertTrue(log.contains("DROP alice dropped " + dropped + ", from Feb 2027"));
    }

    @Test
    void everyRuleHasAPlainAnswer() {
        refused(400, "different roster spots", () -> freeAgents.add(id, alice, free(1, 0), held(alice, 2)));
        refused(409, "isn't on your roster", () -> freeAgents.add(id, alice, free(1, 0), held(bob, 1)));
        refused(409, "another team's roster", () -> freeAgents.add(id, alice, held(bob, 1), held(alice, 1)));
        refused(409, "already on your roster", () -> freeAgents.add(id, alice, held(alice, 1), held(alice, 1)));
        refused(400, "Unknown ticker", () -> freeAgents.add(id, alice, "NOPE", held(alice, 1)));
        refused(400, "Choose a stock to drop", () -> freeAgents.add(id, alice, free(1, 0), " "));
        refused(409, "not on waivers", () -> freeAgents.claim(id, alice, free(1, 0), held(alice, 1)));
        dailyPrices.deleteAllInBatch();
        refused(409, "no closing price", () -> freeAgents.add(id, alice, free(1, 0), held(alice, 1)));
    }

    @Test
    void theAddLimitIsPerMonthAndTradesDoNotCount() {
        trades.accept(id, offer(alice, bob, 1).getId(), bob);
        freeAgents.add(id, alice, free(2, 0), held(alice, 2));
        refused(409, "used your add for Jan 2027", () -> freeAgents.add(id, alice, free(3, 0), held(alice, 3)));
        assertEquals(0, views.freeAgents(id, 3, alice).addsLeft());
        settings.update(id, null, null, 2);
        freeAgents.add(id, alice, free(3, 0), held(alice, 3));
        settings.update(id, null, null, 0);
        refused(409, "doesn't allow", () -> freeAgents.add(id, bob, free(3, 0), held(bob, 3)));
        refused(400, "between 0 and 3", () -> settings.update(id, null, null, 4));
        settings.update(id, null, null, 1);
        startSeason();
        freeAgents.add(id, alice, free(4, 0), held(alice, 4));
    }

    @Test
    void rostersAreFinalInTheLastMonth() {
        draftLeague(1);
        startSeason();
        refused(409, "last month is live", () -> freeAgents.add(id, alice, free(1, 0), held(alice, 1)));
    }

    @Test
    void aDroppedStockGoesOnWaiversForTwoDays() {
        String dropped = held(alice, 1);
        freeAgents.add(id, alice, free(1, 0), dropped);
        refused(409, dropped + " is on waivers until Dec 12, 10:00 AM ET", () -> freeAgents.add(id, bob, dropped, held(bob, 1)));
        assertEquals(Instant.parse("2026-12-12T15:00:00Z"), views.freeAgents(id, 1, bob).stocks().stream()
                .filter(s -> s.ticker().equals(dropped)).findFirst().orElseThrow().waiversUntil());

        // Nobody claims it, so it is first come, first served again.
        clock.advance(Duration.ofHours(48));
        freeAgents.add(id, bob, dropped, held(bob, 1));
        assertEquals(dropped, held(bob, 1));
    }

    @Test
    void theLowestTeamInTheStandingsWinsTheClaim() {
        // January: every stock rises 10%. Alice is long, Bob is short on most, Carol in between.
        saveCalls(ALICE, 0, held(alice, 1));
        saveCalls(BOB, 0, held(bob, 1), rosterIn(bob, 0).toArray(String[]::new));
        saveCalls(CAROL, 0, held(carol, 1), held(carol, 1));
        startSeason();
        Map<String, String> up = new java.util.HashMap<>();
        stocks.findAll().forEach(s -> up.put(s.getTicker(), "110"));
        prices(LocalDate.of(2027, 1, 29), up);
        clock.set("2027-02-02T01:00:00Z");
        season.finalizeMonth(id);

        Team bot = bot();
        String wanted = held(alice, 2);
        freeAgents.add(id, alice, free(2, 0), wanted);
        clock.advance(Duration.ofHours(1));
        WaiverClaim carols = freeAgents.claim(id, carol, wanted, held(carol, 2));
        WaiverClaim bobs = freeAgents.claim(id, bob, wanted, held(bob, 2));
        refused(409, "already have a claim", () -> freeAgents.claim(id, bob, wanted, held(bob, 2)));
        assertEquals(1, views.freeAgents(id, null, bob).claims().size(), "claims are private to their team");

        settler.settleIfDue(id);
        assertEquals(WaiverClaim.PENDING, claims.findById(bobs.getId()).orElseThrow().getStatus());
        clock.advance(Duration.ofHours(47));
        settler.settleIfDue(id);

        assertEquals(WaiverClaim.WON, claims.findById(bobs.getId()).orElseThrow().getStatus());
        assertEquals(WaiverClaim.LOST, claims.findById(carols.getId()).orElseThrow().getStatus());
        assertTrue(claims.findById(carols.getId()).orElseThrow().getReason().contains("went to bob"));
        assertEquals(wanted, held(bob, 2));
        assertTrue(rosterIn(bob, 2).contains(wanted) && !rosterIn(bob, 1).contains(wanted));
        assertTrue(bot.isBot());
    }

    @Test
    void levelTeamsGoByWhoClaimedFirstAndAClaimThatFailsPassesOn() {
        String wanted = held(alice, 2);
        freeAgents.add(id, alice, free(2, 0), wanted);
        String bobsDrop = held(bob, 2);
        WaiverClaim bobs = freeAgents.claim(id, bob, wanted, bobsDrop);
        clock.advance(Duration.ofMinutes(5));
        WaiverClaim carols = freeAgents.claim(id, carol, wanted, held(carol, 2));
        // Bob claimed first, but then trades away the stock he was going to drop.
        trades.accept(id, offer(bob, alice, 2).getId(), alice);
        clock.advance(Duration.ofHours(48));
        settler.settleIfDue(id);

        assertEquals(WaiverClaim.LOST, claims.findById(bobs.getId()).orElseThrow().getStatus());
        assertTrue(claims.findById(bobs.getId()).orElseThrow().getReason().contains("can't drop " + bobsDrop));
        assertEquals(WaiverClaim.WON, claims.findById(carols.getId()).orElseThrow().getStatus());
    }

    @Test
    void aClaimCanBeWithdrawnByItsTeamOnly() {
        String wanted = held(alice, 2);
        freeAgents.add(id, alice, free(2, 0), wanted);
        WaiverClaim bobs = freeAgents.claim(id, bob, wanted, held(bob, 2));
        refused(404, "no such claim", () -> freeAgents.cancelClaim(id, bobs.getId(), carol));
        freeAgents.cancelClaim(id, bobs.getId(), bob);
        refused(409, "already been settled", () -> freeAgents.cancelClaim(id, bobs.getId(), bob));
        clock.advance(Duration.ofHours(48));
        settler.settleIfDue(id);
        assertEquals(WaiverClaim.CANCELLED, claims.findById(bobs.getId()).orElseThrow().getStatus());
    }

    // Waivers that end while the server sleeps are settled before the month locks, not after.
    @Test
    void claimsThatAreDueSettleBeforeTheMonthLocks() {
        String wanted = held(alice, 2);
        freeAgents.add(id, alice, free(2, 0), wanted);
        freeAgents.claim(id, bob, wanted, held(bob, 2));
        startSeason();
        assertTrue(rosterIn(bob, 0).contains(wanted));
        assertTrue(callPicks.findByTeamIdAndMonthIndex(bob.getId(), 0).stream().anyMatch(p -> p.getTicker().equals(wanted)));
        assertTrue(snapshots.findByLeagueIdAndStockIdAndMonthIndex(id, stockId(wanted), -1).isPresent());
    }

    @Test
    void twoTeamsAddingTheSameStockAtOnceMoveItOnce() throws Exception {
        settings.update(id, null, null, 3);
        for (int spot = 1; spot <= 3; spot++) {
            int at = spot;
            String wanted = free(spot, 0);
            List<String> outcomes = RosterIntegrityTest.together(
                    () -> freeAgents.add(id, alice, wanted, held(alice, at)), () -> freeAgents.add(id, bob, wanted, held(bob, at)));
            assertEquals(1, outcomes.stream().filter("ok"::equals).count(), outcomes.toString());
            assertTrue(outcomes.stream().anyMatch(o -> o.contains("another team's roster")), outcomes.toString());
        }
    }
}
