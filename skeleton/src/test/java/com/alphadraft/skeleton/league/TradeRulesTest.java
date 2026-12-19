package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

// The rules of trading: who may offer what, when, how offers end, reviews, and how bots answer.
class TradeRulesTest extends MovesTestBase {

    @Test
    void anAcceptedTradeSwapsTheStocksAndTheirCallsFromTheNextMonth() {
        startSeason();
        String mine = held(alice, 1);
        String theirs = held(bob, 1);
        saveCalls(ALICE, 1, mine, mine);
        saveCalls(BOB, 1, held(bob, 2));

        Trade trade = offer(alice, bob, 1);
        assertEquals(TradeStatus.PROPOSED, trade.getStatus());
        assertEquals(mine, held(alice, 1), "an offer changes nothing");
        trade = trades.accept(id, trade.getId(), bob);

        assertEquals(TradeStatus.EXECUTED, trade.getStatus());
        assertEquals(1, trade.getEffectiveMonth());
        assertEquals(theirs, held(alice, 1));
        assertEquals(mine, held(bob, 1));
        assertTrue(rosterIn(alice, 0).contains(mine), "January keeps the roster it locked with");
        // Alice was short on it with the 2x; her new stock takes that over. Bob's was a plain long.
        assertEquals(CallService.SHORT, call(alice, 1, theirs).getDirection());
        assertTrue(call(alice, 1, theirs).isLevered());
        assertEquals(CallService.LONG, call(bob, 1, mine).getDirection());
        assertFalse(call(bob, 1, mine).isLevered());
        assertTrue(call(bob, 1, held(bob, 2)).isLevered());
        assertTrue(league.recentAudit(id).stream().anyMatch(a -> a.getAction().equals("TRADE")
                && a.getDetail().equals("alice traded " + mine + " to bob for " + theirs + ", from Feb 2027")));
    }

    @Test
    void severalSpotsCanBeSwappedAtOnceAndSwappedBack() {
        String first = held(alice, 2);
        trades.accept(id, offer(alice, bob, 2, 5).getId(), bob);
        assertEquals(first, held(bob, 2));
        trades.accept(id, offer(bob, alice, 2, 5).getId(), alice);
        assertEquals(first, held(alice, 2));
        assertEquals(6, rosterIn(alice, 0).size());
        assertEquals(6, rosterIn(bob, 0).size());
    }

    @Test
    void offersMustCoverTheSameSpotsWithStocksEachTeamHolds() {
        refused(400, "same roster spot", () -> trades.propose(id, alice, bob.getId(), List.of(held(alice, 1)),
                List.of(held(bob, 2)), null, null));
        refused(400, "same roster spot", () -> trades.propose(id, alice, bob.getId(), List.of(held(alice, 1), held(alice, 2)),
                List.of(held(bob, 1)), null, null));
        refused(409, "isn't on your roster", () -> trades.propose(id, alice, bob.getId(), List.of(held(carol, 1)),
                List.of(held(bob, 1)), null, null));
        refused(409, "isn't on bob's roster", () -> trades.propose(id, alice, bob.getId(), List.of(held(alice, 1)),
                List.of(held(carol, 1)), null, null));
        refused(400, "at least one", () -> trades.propose(id, alice, bob.getId(), List.of(), null, null, null));
        refused(400, "another team", () -> trades.propose(id, alice, alice.getId(), List.of(held(alice, 1)),
                List.of(held(alice, 1)), null, null));
        refused(404, "No such team", () -> trades.propose(id, alice, 999_999, List.of(held(alice, 1)),
                List.of(held(bob, 1)), null, null));
        refused(400, "300 characters", () -> trades.propose(id, alice, bob.getId(), List.of(held(alice, 1)),
                List.of(held(bob, 1)), "x".repeat(301), null));
        offer(alice, bob, 1);
        refused(409, "already offered", () -> offer(alice, bob, 1));
    }

    @Test
    void onlyTheRightTeamCanAnswerOrWithdraw() {
        Trade trade = offer(alice, bob, 1);
        refused(403, "Only the other team", () -> trades.accept(id, trade.getId(), alice));
        refused(403, "not made to you", () -> trades.accept(id, trade.getId(), carol));
        refused(403, "not made to you", () -> trades.reject(id, trade.getId(), alice));
        refused(403, "Only the team that made", () -> trades.cancel(id, trade.getId(), bob));
        refused(404, "no such trade", () -> trades.accept(id, 999_999, bob));

        trades.reject(id, trade.getId(), bob);
        assertEquals(TradeStatus.REJECTED, reload(trade).getStatus());
        refused(409, "already been turned down", () -> trades.accept(id, trade.getId(), bob));

        Trade second = offer(alice, bob, 1);
        trades.cancel(id, second.getId(), alice);
        refused(409, "was cancelled", () -> trades.accept(id, second.getId(), bob));
    }

    @Test
    void acceptingOneOfferCancelsTheOthersWithTheSameStocks() {
        Trade toBob = offer(alice, bob, 1);
        Trade toCarol = offer(alice, carol, 1);
        Trade fromCarol = offer(carol, bob, 1, 2);
        Trade unrelated = offer(alice, carol, 3);

        trades.accept(id, toBob.getId(), bob);

        assertEquals(TradeStatus.CANCELLED, reload(toCarol).getStatus());
        assertTrue(reload(toCarol).getReason().contains("another deal"));
        assertEquals(TradeStatus.CANCELLED, reload(fromCarol).getStatus());
        assertEquals(TradeStatus.PROPOSED, reload(unrelated).getStatus());
    }

    @Test
    void droppingAStockCancelsOffersForIt() {
        Trade trade = offer(alice, bob, 2);
        String dropped = held(bob, 2);
        freeAgents.add(id, bob, free(2, 0), dropped);
        assertEquals(TradeStatus.CANCELLED, reload(trade).getStatus());
        assertEquals(dropped + " was dropped.", reload(trade).getReason());
    }

    @Test
    void aCounterOfferTurnsDownTheFirst() {
        Trade first = offer(alice, bob, 1);
        Trade counter = trades.propose(id, bob, alice.getId(), List.of(held(bob, 2)), List.of(held(alice, 2)), null, first.getId());
        assertEquals(TradeStatus.REJECTED, reload(first).getStatus());
        assertEquals("bob made a counter-offer.", reload(first).getReason());
        assertEquals(TradeStatus.PROPOSED, counter.getStatus());
        Trade toBob = offer(alice, bob, 3);
        refused(400, "not made to you", () -> trades.propose(id, carol, alice.getId(), List.of(held(carol, 4)),
                List.of(held(alice, 4)), null, toBob.getId()));
    }

    @Test
    void offersExpireAfterThreeDaysOrWhenCallsLock() {
        Trade slow = offer(alice, bob, 1);
        assertEquals(Instant.parse("2026-12-13T15:00:00Z"), slow.getExpiresAt());
        clock.advance(Duration.ofHours(72));
        refused(409, "has expired", () -> trades.accept(id, slow.getId(), bob));
        settler.settleIfDue(id);
        assertEquals(TradeStatus.EXPIRED, reload(slow).getStatus());

        clock.set("2026-12-30T15:00:00Z");
        Trade late = offer(alice, bob, 1);
        assertEquals(Instant.parse("2027-01-01T05:00:00Z"), late.getExpiresAt(), "midnight in New York");
        clock.set("2026-12-31T20:00:00Z");
        season.startSeason(id); // the commissioner starts a little early
        assertEquals(TradeStatus.EXPIRED, reload(late).getStatus());
        assertTrue(reload(late).getReason().contains("Jan 2027 calls locked"));
    }

    @Test
    void tradesCloseBeforeTheLastMonth() {
        // Five months from January: the last trade has to count by April, so the deadline is April 1.
        startSeason();
        for (int month = 0; month < 3; month++) {
            prices(LocalDate.of(2027, month + 2, 1), Map.of());
            if (month == 2) {
                offer(alice, bob, 1);
            }
            season.finalizeMonth(id);
        }
        assertEquals(3, current().getCurrentMonth());
        refused(409, "Trades closed on Apr 1", () -> offer(alice, bob, 1));
        assertFalse(views.center(id, alice, false).window().open());
        // Pickups go on until the last month is live.
        freeAgents.add(id, alice, free(1, 0), held(alice, 1));
    }

    @Test
    void shortSeasonsHaveNoTrading() {
        draftLeague(2);
        refused(409, "two months or fewer", () -> offer(alice, bob, 1));
    }

    @Test
    void thereIsNoTradingOutsideTheSeason() {
        int open = league.create(new LeagueService.Settings("Not yet", 6, null, "2027-01", 90, 5)).getId();
        League early = league.league(open);
        assertEquals("Trading opens once the draft is over.", views.center(open, null, true).window().reason());
        assertNull(views.center(open, null, true).window().month());
        assertEquals(LeagueStatus.REGISTRATION, early.getStatus());
    }

    @Test
    void aReviewedTradeWaitsADayAndThenGoesThrough() {
        settings.update(id, true, null, null);
        Trade other = offer(carol, bob, 1);
        Trade trade = trades.accept(id, offer(alice, bob, 1).getId(), bob);
        assertEquals(TradeStatus.ACCEPTED, trade.getStatus());
        assertEquals(Instant.parse("2026-12-11T15:00:00Z"), trade.getReviewEndsAt());
        assertEquals(TradeStatus.CANCELLED, reload(other).getStatus());
        String mine = held(alice, 1);
        assertEquals(rosterIn(alice, 0).get(0), mine, "nothing moves yet");

        refused(409, "still in review", () -> offer(alice, carol, 1));
        refused(409, "still in review", () -> freeAgents.add(id, alice, free(1, 0), mine));

        clock.advance(Duration.ofHours(24));
        settler.settleIfDue(id);
        assertEquals(TradeStatus.EXECUTED, reload(trade).getStatus());
        assertEquals(mine, held(bob, 1));
    }

    @Test
    void theCommissionerCanVetoInTimeButNotTheirOwnTrade() {
        settings.update(id, true, null, null);
        String mine = held(alice, 1);
        Trade trade = trades.accept(id, offer(alice, bob, 1).getId(), bob);
        refused(403, "your own team", () -> trades.veto(id, trade.getId(), alice, null));
        trades.veto(id, trade.getId(), carol, "Too one-sided");
        assertEquals(TradeStatus.VETOED, reload(trade).getStatus());
        assertEquals("Too one-sided", reload(trade).getReason());
        assertEquals(mine, held(alice, 1));
        // The veto is in the log for the two teams and the commissioner, and for nobody else.
        assertEquals(1, views.log(id, alice, false, 0, 25).total());
        assertEquals(0, views.log(id, carol, false, 0, 25).total());
        assertEquals(1, views.log(id, carol, true, 0, 25).total());

        Trade open = offer(alice, bob, 2);
        refused(409, "not in review", () -> trades.veto(id, open.getId(), null, null));
        Trade done = trades.accept(id, open.getId(), bob);
        clock.advance(Duration.ofHours(24));
        refused(409, "not in review", () -> trades.veto(id, done.getId(), null, null));
    }

    @Test
    void aReviewThatCrossesTheLockLandsAMonthLater() {
        settings.update(id, true, null, null);
        startSeason();
        clock.set("2027-01-31T20:00:00Z"); // nine hours before February locks
        Trade offered = offer(alice, bob, 1);
        assertEquals("Mar 2027", views.trade(id, offered.getId(), bob, false).effectiveLabel());
        Trade trade = trades.accept(id, offered.getId(), bob);
        assertEquals(2, trade.getEffectiveMonth());
        String mine = held(alice, 1);

        clock.set("2027-02-01T22:00:00Z"); // the review is over before January has been closed
        settler.settleIfDue(id);
        assertEquals(TradeStatus.EXECUTED, reload(trade).getStatus());
        assertTrue(rosterIn(alice, 1).contains(mine));
        assertFalse(rosterIn(alice, 2).contains(mine));

        // The calls still follow the spot when March's sheet is written.
        saveCalls(ALICE, 1, mine, mine);
        prices(LocalDate.of(2027, 2, 1), Map.of());
        season.finalizeMonth(id);
        prices(LocalDate.of(2027, 2, 28), Map.of());
        season.finalizeMonth(id);
        assertEquals(CallService.SHORT, call(alice, 2, held(alice, 1)).getDirection());
        assertTrue(call(alice, 2, held(alice, 1)).isLevered());
    }

    @Test
    void aReviewThatWouldMissTheDeadlineIsRefused() {
        settings.update(id, true, null, null);
        startSeason();
        prices(LocalDate.of(2027, 2, 1), Map.of());
        season.finalizeMonth(id);
        prices(LocalDate.of(2027, 3, 1), Map.of());
        season.finalizeMonth(id);
        clock.set("2027-03-31T20:00:00Z");
        refused(409, "too late to trade", () -> offer(alice, bob, 1));
    }

    @Test
    void botsAcceptStocksWithBetterMomentumAndSayWhy() {
        Team bot = bot();
        String mine = held(alice, 1);
        String theirs = held(bot, 1);
        prices(LocalDate.of(2026, 12, 10), Map.of(mine, "108.1", theirs, "102.4"));
        Trade trade = offer(alice, bot, 1);
        assertEquals(TradeStatus.EXECUTED, trade.getStatus());
        assertEquals("Accepted: " + mine + " is up 8.1% over 3 months vs " + theirs + "'s +2.4%.", trade.getReason());
        assertEquals(theirs, held(alice, 1));

        // One offer per bot a month, yes or no. Other bots can still be asked.
        refused(409, "one offer per team a month", () -> offer(alice, bot, 2));
        Team other = league.seatedTeams(id).stream().filter(t -> t.isBot() && t.getId() != bot.getId()).findFirst().orElseThrow();
        assertEquals(TradeStatus.EXECUTED, offer(alice, other, 2).getStatus(), "level stocks are good enough");
        startSeason();
        assertEquals(TradeStatus.EXECUTED, offer(alice, bot, 2).getStatus(), "a new month, a new offer");
    }

    @Test
    void botsDeclineWeakerStocksAndCanBeTurnedOff() {
        Team bot = bot();
        prices(LocalDate.of(2026, 12, 10), Map.of(held(alice, 1), "95", held(alice, 2), "110", held(bot, 1), "120"));
        Trade trade = offer(alice, bot, 1, 2);
        assertEquals(TradeStatus.REJECTED, trade.getStatus());
        assertTrue(trade.getReason().startsWith("Declined: ") && trade.getReason().contains("averaged +2.5% over 3 months vs +10.0%"),
                trade.getReason());

        settings.update(id, null, false, null);
        refused(409, "Bots don't trade", () -> offer(bob, bot, 1));
    }

    // With less than three months of history both sides are measured from the same first day.
    @Test
    void botsCompareOverTheHistoryThereIs() {
        dailyPrices.deleteAllInBatch();
        Team bot = bot();
        prices(LocalDate.of(2026, 12, 9), Map.of());
        assertTrue(offer(alice, bot, 1).getReason().contains("not enough price history"));
        prices(LocalDate.of(2026, 12, 10), Map.of(held(bob, 1), "101"));
        assertTrue(offer(bob, bot, 1).getReason().contains("is up 1.0% since Dec 9"));
    }

    @Test
    void twoTeamsAcceptingTheSameStockAtOnceMoveItOnce() throws Exception {
        for (int spot = 1; spot <= 6; spot++) {
            Trade toBob = offer(alice, bob, spot);
            Trade toCarol = offer(alice, carol, spot);
            List<String> outcomes = RosterIntegrityTest.together(
                    () -> trades.accept(id, toBob.getId(), bob), () -> trades.accept(id, toCarol.getId(), carol));
            assertEquals(1, outcomes.stream().filter("ok"::equals).count(), outcomes.toString());
            List<Integer> held = rosters.rosters(id).held().stream().map(RosterSlot::getStockId).toList();
            assertEquals(36, held.size());
            assertEquals(36, held.stream().distinct().count());
        }
    }
}
