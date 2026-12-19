package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

// The season starts by itself with its first month, January 2027 in these leagues.
class SeasonAutoStartTest extends MovesTestBase {

    @Autowired PriceSnapshotRepository snapshots;
    @Autowired LeagueAuditRepository audit;

    private LeagueStatus status() {
        return league.league(id).getStatus();
    }

    private void draftEnded(String at) {
        clock.set(at);
        league.log(id, "DRAFT", "Draft complete. Calls for the first month are open.");
    }

    private void priceRosters(String day, String close) {
        Map<String, String> closes = new java.util.HashMap<>();
        rosters.rosters(id).at(0).forEach(slot -> closes.put(slot.getTicker(), close));
        prices(LocalDate.parse(day), closes);
    }

    private BigDecimal startPrice() {
        RosterSlot slot = rosters.rosters(id).at(0).get(0);
        return snapshots.findByLeagueIdAndStockIdAndMonthIndex(id, slot.getStockId(), -1).orElseThrow().effective();
    }

    @Test
    void startsOnTheFirstAndCountsFromTheLastCloseBeforeTheMonth() {
        draftEnded("2026-12-20T18:00:00Z");
        priceRosters("2026-12-31", "100");
        clock.set("2027-01-01T04:59:00Z"); // 11:59 PM on December 31 in New York
        assertFalse(season.startIfDue(id));

        // The server slept until the first trading day of the month was over.
        priceRosters("2027-01-04", "120");
        clock.set("2027-01-05T02:00:00Z");
        assertTrue(season.startIfDue(id));
        assertEquals(LeagueStatus.IN_SEASON, status());
        assertEquals(0, new BigDecimal("100").compareTo(startPrice()));
        assertFalse(season.startIfDue(id), "it starts once");
    }

    @Test
    void aLateDraftLeavesADayForCallsAndCountsFromTheLatestClose() {
        draftEnded("2027-01-10T18:00:00Z");
        priceRosters("2026-12-31", "100");
        priceRosters("2027-01-08", "120");
        clock.set("2027-01-11T17:00:00Z");
        assertFalse(season.startIfDue(id));
        assertEquals(LeagueStatus.PRESEASON, status());

        clock.set("2027-01-11T18:30:00Z");
        assertTrue(season.startIfDue(id));
        assertEquals(0, new BigDecimal("120").compareTo(startPrice()));
    }

    @Test
    void aMissedMonthIsLeftToTheCommissioner() {
        draftEnded("2026-12-20T18:00:00Z");
        priceRosters("2026-12-31", "100");
        clock.set("2027-02-01T18:00:00Z");
        assertFalse(season.startIfDue(id));
        assertEquals(LeagueStatus.PRESEASON, status());
    }
}
