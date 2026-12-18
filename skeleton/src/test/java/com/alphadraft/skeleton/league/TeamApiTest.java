package com.alphadraft.skeleton.league;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// Team pages, the what-if card and the calls page's extras over HTTP, before and after trades.
@AutoConfigureMockMvc
class TeamApiTest extends MovesTestBase {

    private static final String OUTSIDER = "outsider@moves.test";

    @Autowired MockMvc mockMvc;
    @Autowired TokenService tokens;
    @Autowired UserRepository users;

    private ResultActions as(String email, MockHttpServletRequestBuilder request) throws Exception {
        User user = users.findByEmail(email).orElseGet(() -> users.save(new User(email, "hash", Role.PLAYER)));
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.issue(user)));
    }

    private ResultActions read(String email, String path) throws Exception {
        return as(email, get("/leagues/" + id + path));
    }

    private ResultActions draft(String email, int month, Map<String, String> directions, String levered) throws Exception {
        String calls = directions.entrySet().stream().map(e -> "\"" + e.getKey() + "\":\"" + e.getValue() + "\"")
                .collect(Collectors.joining(","));
        return as(email, put("/leagues/" + id + "/calls/" + month + "/draft").contentType("application/json")
                .content("{\"directions\":{" + calls + "},\"levered\":" + (levered == null ? null : "\"" + levered + "\"") + "}"));
    }

    private Map<String, String> allLong(Team team, int month) {
        Map<String, String> out = new HashMap<>();
        rosterIn(team, month).forEach(ticker -> out.put(ticker, CallService.LONG));
        return out;
    }

    private static List<String> tickers(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    private static String team(Team team) {
        return "/teams/" + team.getId();
    }

    // The bug this replaced: after a trade the page showed this month's roster for next month's calls.
    @Test
    void theCallsOfEachMonthAreForTheRosterOfThatMonth() throws Exception {
        startSeason();
        String mine = held(alice, 1);
        String theirs = held(bob, 1);
        trades.accept(id, offer(alice, bob, 1).getId(), bob);

        assertEquals(rosterIn(alice, 0), tickers(read(ALICE, "/calls/0"), "$.picks[*].ticker"));
        assertTrue(rosterIn(alice, 0).contains(mine));
        List<String> next = tickers(read(ALICE, "/calls/1"), "$.picks[*].ticker");
        assertEquals(rosterIn(alice, 1), next);
        assertTrue(next.contains(theirs) && !next.contains(mine));
        read(ALICE, "/calls/1").andExpect(jsonPath("$.picks[0].replaces").value(mine))
                .andExpect(jsonPath("$.picks[1].replaces").value(nullValue()));

        Map<String, String> calls = allLong(alice, 1);
        calls.put(theirs, CallService.SHORT);
        draft(ALICE, 1, calls, theirs).andExpect(status().isOk()).andExpect(jsonPath("$.levered").value(theirs));
        as(ALICE, post("/leagues/" + id + "/calls/1/submit")).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("SUBMITTED"));
        assertEquals(CallService.SHORT, call(alice, 1, theirs).getDirection());

        // The month closes; the past month still shows the stock that was traded away, and its score.
        prices(LocalDate.of(2027, 1, 29), Map.of(mine, "110", theirs, "90"));
        clock.set("2027-02-02T01:00:00Z");
        season.finalizeMonth(id);
        assertEquals(rosterIn(alice, 0), tickers(read(ALICE, "/calls/0"), "$.picks[*].ticker"));
        read(BOB, team(alice) + "/calls/0").andExpect(jsonPath("$.picks[0].ticker").value(mine))
                .andExpect(jsonPath("$.picks[0].returnPct").value(closeTo(10, 1e-6)))
                .andExpect(jsonPath("$.finished").value(true));
        read(BOB, team(alice) + "/calls/1").andExpect(jsonPath("$.picks[0].ticker").value(theirs))
                .andExpect(jsonPath("$.picks[0].direction").value("SHORT"));
    }

    @Test
    void aMonthNobodyHasTouchedShowsTheCallsThatWouldCarryOver() throws Exception {
        startSeason();
        read(ALICE, "/calls/1").andExpect(jsonPath("$.state").value("UNTOUCHED"))
                .andExpect(jsonPath("$.editable").value(true))
                .andExpect(jsonPath("$.submitted").value(false))
                .andExpect(jsonPath("$.picks", hasSize(6)))
                .andExpect(jsonPath("$.picks[0].direction").value("LONG"))
                .andExpect(jsonPath("$.levered").value(levered(alice, 0)))
                .andExpect(jsonPath("$.locksAt").value("2027-02-01T05:00:00Z"));
        // Looking writes nothing.
        assertTrue(callPicks.findByTeamIdAndMonthIndex(alice.getId(), 1).isEmpty());
        read(ALICE, "/calls/2").andExpect(jsonPath("$.state").value("NOT_OPEN"))
                .andExpect(jsonPath("$.picks", hasSize(6)))
                .andExpect(jsonPath("$.picks[0].direction").value(nullValue()));
        read(ALICE, "/calls/0").andExpect(jsonPath("$.state").value("LOCKED"))
                .andExpect(jsonPath("$.carriedOver").value(true));
    }

    private String levered(Team team, int month) {
        return callPicks.findByTeamIdAndMonthIndex(team.getId(), month).stream().filter(CallPick::isLevered)
                .findFirst().orElseThrow().getTicker();
    }

    @Test
    void aDraftIsKeptButNotSubmittedAndCountsWhenTheMonthLocks() throws Exception {
        Map<String, String> calls = allLong(alice, 0);
        String shorted = held(alice, 3);
        calls.put(shorted, CallService.SHORT);
        draft(ALICE, 0, calls, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("DRAFT"))
                .andExpect(jsonPath("$.submitted").value(false))
                .andExpect(jsonPath("$.savedAt").value("2026-12-10T15:00:00Z"))
                .andExpect(jsonPath("$.levered").value(nullValue()));
        as(ALICE, post("/leagues/" + id + "/calls/0/submit")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("2x")));
        assertTrue(league.recentAudit(id).stream().noneMatch(entry -> entry.getAction().equals("CALLS")), "drafts stay out of the log");

        // Changing calls after submitting keeps them submitted.
        draft(BOB, 0, allLong(bob, 0), held(bob, 2));
        as(BOB, post("/leagues/" + id + "/calls/0/submit")).andExpect(status().isOk());
        draft(BOB, 0, allLong(bob, 0), held(bob, 5)).andExpect(jsonPath("$.state").value("SUBMITTED"))
                .andExpect(jsonPath("$.levered").value(held(bob, 5)));

        startSeason();
        assertEquals(CallService.SHORT, call(alice, 0, shorted).getDirection());
        read(ALICE, "/calls/0").andExpect(jsonPath("$.note").value("Locked automatically (last saved calls)"))
                .andExpect(jsonPath("$.carriedOver").value(false));
        read(CAROL, "/calls/0").andExpect(jsonPath("$.carriedOver").value(true));
        draft(ALICE, 0, calls, shorted).andExpect(status().isConflict());
    }

    @Test
    void aDraftForAnOldRosterIsRefusedAndOnlyMembersSave() throws Exception {
        startSeason();
        Map<String, String> stale = allLong(alice, 1);
        String mine = held(alice, 1);
        trades.accept(id, offer(alice, bob, 1).getId(), bob);
        draft(ALICE, 1, stale, mine).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("roster has changed")));
        Map<String, String> odd = allLong(alice, 1);
        odd.put(held(alice, 2), "SIDEWAYS");
        draft(ALICE, 1, odd, null).andExpect(status().isBadRequest());
        draft(OUTSIDER, 1, stale, null).andExpect(status().isForbidden());
        as(OUTSIDER, post("/leagues/" + id + "/calls/1/copy-previous")).andExpect(status().isForbidden());
        mockMvc.perform(get("/leagues/" + id + team(alice))).andExpect(status().isUnauthorized());
    }

    @Test
    void lastMonthsCallsCanBeCopiedSpotBySpot() throws Exception {
        String mine = held(alice, 1);
        String second = held(alice, 2);
        as(ALICE, post("/leagues/" + id + "/calls/0/copy-previous")).andExpect(status().isConflict());
        saveCalls(ALICE, 0, mine, mine, second);
        startSeason();
        draft(ALICE, 1, allLong(alice, 1), held(alice, 6)).andExpect(status().isOk());
        String theirs = held(bob, 1);
        trades.accept(id, offer(alice, bob, 1).getId(), bob);

        as(ALICE, post("/leagues/" + id + "/calls/1/copy-previous")).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("DRAFT"))
                .andExpect(jsonPath("$.levered").value(theirs))
                .andExpect(jsonPath("$.picks[0].ticker").value(theirs))
                .andExpect(jsonPath("$.picks[0].direction").value("SHORT"))
                .andExpect(jsonPath("$.picks[1].direction").value("SHORT"))
                .andExpect(jsonPath("$.picks[2].direction").value("LONG"));
        assertEquals(1, callPicks.findByTeamIdAndMonthIndex(alice.getId(), 1).stream().filter(CallPick::isLevered).count());
        as(ALICE, post("/leagues/" + id + "/calls/0/copy-previous")).andExpect(status().isConflict());
    }

    @Test
    void aTeamPageShowsTheTeamToEveryoneAndItsCallsOnlyOnceLocked() throws Exception {
        read(BOB, team(alice)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("alice"))
                .andExpect(jsonPath("$.mine").value(false))
                .andExpect(jsonPath("$.rank").value(nullValue()))
                .andExpect(jsonPath("$.roster", hasSize(6)))
                .andExpect(jsonPath("$.months[0].callsVisible").value(false));
        startSeason();
        read(ALICE, "/calls/1");
        long aliceId = users.findByEmail(ALICE).orElseThrow().getId();
        String body = read(BOB, team(alice)).andExpect(status().isOk())
                .andExpect(jsonPath("$.owner.userId").value(aliceId))
                .andExpect(jsonPath("$.owner.name").value("Player " + aliceId))
                .andExpect(jsonPath("$.teamCount").value(6))
                .andExpect(jsonPath("$.livePoints").value(closeTo(0, 1e-9)))
                .andExpect(jsonPath("$.months", hasSize(5)))
                .andExpect(jsonPath("$.months[0].live").value(true))
                .andExpect(jsonPath("$.months[0].callsVisible").value(true))
                .andExpect(jsonPath("$.months[1].callsVisible").value(false))
                .andExpect(jsonPath("$.months[1].points").value(nullValue()))
                .andExpect(jsonPath("$.roster[0].source").value("DRAFT"))
                .andExpect(jsonPath("$.roster[0].draftRound").value(1))
                .andExpect(jsonPath("$.roster[0].price").value(100))
                .andReturn().getResponse().getContentAsString();
        assertTrue(!body.contains("@"), "no email addresses");
        read(ALICE, team(alice)).andExpect(jsonPath("$.mine").value(true)).andExpect(jsonPath("$.months[1].callsVisible").value(true));
        read(BOB, team(alice) + "/calls/1").andExpect(status().isForbidden());
        read(BOB, team(alice) + "/calls/9").andExpect(status().isBadRequest());
        read(BOB, team(bot())).andExpect(jsonPath("$.bot").value(true)).andExpect(jsonPath("$.owner").value(nullValue()));
        read(BOB, "/teams/999999").andExpect(status().isNotFound());
        read(BOB, team(alice) + "?month=7").andExpect(status().isBadRequest());
    }

    @Test
    void aTeamPageFollowsTradesAndPickupsByMonth() throws Exception {
        startSeason();
        String mine = held(alice, 1);
        String theirs = held(bob, 1);
        String dropped = held(alice, 4);
        String added = free(4, 0);
        trades.accept(id, offer(alice, bob, 1).getId(), bob);
        freeAgents.add(id, alice, added, dropped);

        read(CAROL, team(alice)).andExpect(jsonPath("$.roster[*].ticker", hasItem(mine)))
                .andExpect(jsonPath("$.roster[*].ticker", not(hasItem(theirs))))
                .andExpect(jsonPath("$.moves", hasSize(2)))
                .andExpect(jsonPath("$.moves[0].out").value(mine))
                .andExpect(jsonPath("$.moves[0].in").value(theirs))
                .andExpect(jsonPath("$.moves[0].label").value("Feb 2027"))
                .andExpect(jsonPath("$.moves[1].in").value(added));
        read(CAROL, team(alice) + "?month=1").andExpect(jsonPath("$.rosterLabel").value("Feb 2027"))
                .andExpect(jsonPath("$.roster[0].ticker").value(theirs))
                .andExpect(jsonPath("$.roster[0].source").value("TRADE"))
                .andExpect(jsonPath("$.roster[0].sinceLabel").value("Feb 2027"))
                .andExpect(jsonPath("$.roster[3].ticker").value(added))
                .andExpect(jsonPath("$.roster[3].source").value("PICKUP"))
                .andExpect(jsonPath("$.roster[3].draftRound").value(nullValue()));
    }

    @Test
    void theReportCardUsesTheMonthsRosterAndHidesOpenMonths() throws Exception {
        String mine = held(alice, 1);
        String second = held(alice, 2);
        saveCalls(ALICE, 0, mine);
        read(ALICE, team(alice) + "/whatif/0").andExpect(status().isConflict());
        startSeason();
        String theirs = held(bob, 1);
        trades.accept(id, offer(alice, bob, 1).getId(), bob);
        prices(LocalDate.of(2027, 1, 29), Map.of(mine, "110", second, "85", theirs, "150"));

        read(BOB, team(alice) + "/whatif/0").andExpect(status().isOk()).andExpect(jsonPath("$.provisional").value(true))
                .andExpect(jsonPath("$.actual").value(closeTo(5, 1e-6)));
        clock.set("2027-02-02T01:00:00Z");
        season.finalizeMonth(id);
        read(BOB, team(alice) + "/whatif/0").andExpect(jsonPath("$.provisional").value(false))
                .andExpect(jsonPath("$.picks", hasSize(6)))
                .andExpect(jsonPath("$.picks[0].ticker").value(mine))
                .andExpect(jsonPath("$.picks[0].points").value(closeTo(20, 1e-6)))
                .andExpect(jsonPath("$.actual").value(closeTo(5, 1e-6)))
                .andExpect(jsonPath("$.perfect").value(closeTo(40, 1e-6)))
                .andExpect(jsonPath("$.allLong").value(closeTo(5, 1e-6)))
                .andExpect(jsonPath("$.bestFix.ticker").value(second))
                .andExpect(jsonPath("$.bestFix.gain").value(closeTo(30, 1e-6)));
        double scored = season.standings(id).stream().filter(r -> r.teamId() == alice.getId()).findFirst().orElseThrow()
                .monthly().get(0);
        assertEquals(5, scored, 1e-6);
        read(BOB, team(alice) + "/whatif/2").andExpect(status().isForbidden());
        read(ALICE, team(alice) + "/whatif/2").andExpect(status().isConflict());
    }
}
