package com.alphadraft.skeleton.league;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.league.insights.MarketBenchmark;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.price.PriceRefreshFinished;
import com.alphadraft.skeleton.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// The recap and power ranking endpoints over HTTP, on a league that trades along the way.
@AutoConfigureMockMvc
class InsightsApiTest extends MovesTestBase {

    @Autowired MockMvc mockMvc;
    @Autowired TokenService tokens;
    @Autowired UserRepository users;
    @Autowired MarketBenchmark market;

    @BeforeEach
    void freshPrices() {
        // The tests share a server, and each has its own January. From back here, every month is recent.
        clock.set("2026-11-10T15:00:00Z");
        market.onPrices(new PriceRefreshFinished(0));
        clock.set("2026-12-10T15:00:00Z");
    }

    private ResultActions read(String email, Role role, String path) throws Exception {
        User user = users.findByEmail(email).orElseGet(() -> users.save(new User(email, "hash", role)));
        return mockMvc.perform(get("/leagues/" + id + path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.issue(user)));
    }

    private static double number(String json, String path) {
        List<Number> found = JsonPath.read(json, path);
        return found.get(0).doubleValue();
    }

    private ResultActions read(String email, String path) throws Exception {
        return read(email, Role.PLAYER, path);
    }

    // January with Alice's first stock up 10% and Bob's down 20%; every other stock stays at $100.
    private void january() {
        prices(LocalDate.of(2026, 12, 31), Map.of());
        startSeason();
        prices(LocalDate.of(2027, 1, 29), Map.of(held(alice, 1), "110", held(bob, 1), "80"));
        clock.set("2027-02-02T01:00:00Z");
        season.finalizeMonth(id);
    }

    @Test
    void beforeTheFirstScoredMonthThereIsNothingToReadYet() throws Exception {
        startSeason();
        read(ALICE, "/recaps").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        read(ALICE, "/recaps/0").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Jan 2027 has not been scored yet."));
        read(ALICE, "/recaps/9").andExpect(status().isNotFound());
        read(ALICE, "/power-rankings").andExpect(status().isOk()).andExpect(jsonPath("$.month").value(nullValue()))
                .andExpect(jsonPath("$.rows", hasSize(0)));
    }

    @Test
    void onlyMembersAndWhoeverRunsTheLeagueCanRead() throws Exception {
        january();
        for (String path : List.of("/recaps", "/recaps/0", "/power-rankings")) {
            read("outsider@moves.test", path).andExpect(status().isForbidden());
            read("boss@moves.test", Role.ADMIN, path).andExpect(status().isOk());
            mockMvc.perform(get("/leagues/" + id + path)).andExpect(status().isUnauthorized());
        }
        read("boss@moves.test", Role.ADMIN, "/recaps/0").andExpect(jsonPath("$.myTeamId").value(nullValue()));
    }

    @Test
    void aScoredMonthHasARecap() throws Exception {
        String star = held(alice, 1);
        String dud = held(bob, 1);
        saveCalls(ALICE, 0, star);
        saveCalls(BOB, 0, dud);
        saveCalls(CAROL, 0, held(carol, 1));
        january();

        read(BOB, "/recaps").andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].label").value("Jan 2027"))
                .andExpect(jsonPath("$[0].winners[0].name").value("alice"))
                .andExpect(jsonPath("$[0].scoredAt").value("2027-02-02T01:00:00Z"));
        long aliceId = users.findByEmail(ALICE).map(User::getId).orElseThrow();
        String body = read(BOB, "/recaps/0").andExpect(status().isOk())
                .andExpect(jsonPath("$.myTeamId").value(bob.getId()))
                .andExpect(jsonPath("$.teams", hasSize(6)))
                .andExpect(jsonPath("$.teams[?(@.id == " + alice.getId() + ")].ownerId").value((int) aliceId))
                .andExpect(jsonPath("$.headlines[0].line.text").value(containsString("alice won Jan 2027 with +20.0")))
                .andExpect(jsonPath("$.table[0].points").value(closeTo(20, 1e-6)))
                .andExpect(jsonPath("$.best[0].ticker").value(star))
                .andExpect(jsonPath("$.worst[0].ticker").value(dud))
                .andExpect(jsonPath("$.worst[0].points").value(closeTo(-40, 1e-6)))
                .andExpect(jsonPath("$.draft.bust.ticker").value(dud))
                .andReturn().getResponse().getContentAsString();
        assertTrue(!body.contains("@"), "no email addresses");
        // One stock up 10% and one down 20%, averaged over the pool, seven times.
        Number benchmark = JsonPath.read(body, "$.market.points");
        assertEquals(-70.0 / stocks.findAll().size(), benchmark.doubleValue(), 1e-6);
        read(BOB, "/recaps/1").andExpect(status().isNotFound());
    }

    // Trades, shorts and carried-over calls included, the recap adds up to the standings.
    @Test
    void theNumbersMatchTheStandings() throws Exception {
        String mine = held(alice, 1);
        String theirs = held(bob, 1);
        saveCalls(ALICE, 0, mine, held(alice, 2));
        prices(LocalDate.of(2026, 12, 31), Map.of());
        startSeason();
        trades.accept(id, offer(alice, bob, 1).getId(), bob);
        saveCalls(ALICE, 1, theirs, held(alice, 3));
        prices(LocalDate.of(2027, 1, 29), Map.of(mine, "110", theirs, "80"));
        clock.set("2027-02-02T01:00:00Z");
        season.finalizeMonth(id);
        Map<String, String> end = new HashMap<>(Map.of(mine, "99", theirs, "120", held(alice, 3), "91"));
        prices(LocalDate.of(2027, 2, 26), end);
        clock.set("2027-03-02T01:00:00Z");
        season.finalizeMonth(id);

        String recap = read(CAROL, "/recaps/1").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String power = read(CAROL, "/power-rankings").andExpect(jsonPath("$.month").value(1))
                .andExpect(jsonPath("$.months", hasSize(2)))
                .andExpect(jsonPath("$.market.seasonPoints").exists()).andReturn().getResponse().getContentAsString();
        for (SeasonService.StandingRow row : season.standings(id)) {
            String team = "$.table[?(@.teamId == " + row.teamId() + ")]";
            assertEquals(row.monthly().get(1), number(recap, team + ".points"), 1e-9, row.name());
            assertEquals(row.total(), number(recap, team + ".seasonPoints"), 1e-9, row.name());
            assertEquals(row.total(), number(power, "$.rows[?(@.team.id == " + row.teamId() + ")].seasonPoints"), 1e-9, row.name());
        }
        assertEquals(1, number(recap, "$.table[?(@.teamId == " + alice.getId() + ")].seasonRank"));
        read(CAROL, "/power-rankings?month=0").andExpect(jsonPath("$.rows[0].move").value(0));
        read(CAROL, "/power-rankings?month=2").andExpect(status().isNotFound());
    }

    // A league whose months are older than the stored prices still has a recap, without the market.
    @Test
    void withoutEnoughPricesTheMarketIsLeftOut() throws Exception {
        startSeason();
        clock.set("2027-02-02T01:00:00Z");
        season.finalizeMonth(id);
        read(ALICE, "/recaps/0").andExpect(status().isOk()).andExpect(jsonPath("$.market").value(nullValue()));
        read(ALICE, "/power-rankings").andExpect(status().isOk()).andExpect(jsonPath("$.market").value(nullValue()));
    }
}
