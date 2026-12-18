package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.dev.DemoCast;
import com.alphadraft.skeleton.dev.DemoDataSeeder;
import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

// The league pages run a handful of queries per request, however many teams and months a league
// has, and still answer what the old per-team lookups did. Runs on the dev demo data: eight
// teams per league, a finished season and a live one.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:league-query-count-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
            + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
    "spring.jpa.properties.hibernate.generate_statistics=true",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
@ActiveProfiles("dev")
@AutoConfigureMockMvc
class LeagueQueryCountTest {

    @Autowired MockMvc mockMvc;
    @Autowired EntityManagerFactory entityManagerFactory;
    @Autowired TokenService tokens;
    @Autowired UserRepository users;
    @Autowired LeagueService leagues;
    @Autowired TeamRepository teams;
    @Autowired DraftPickRepository draftPicks;
    @Autowired CallPickRepository callPicks;
    @Autowired PriceSnapshotRepository snapshots;
    @Autowired DailyPriceRepository prices;
    @Autowired TrophyRepository trophies;

    private League league(String name) {
        return leagues.all().stream().filter(l -> l.getName().equals(name)).findFirst().orElseThrow();
    }

    // Statements the database ran for one request by Alex, and the answer.
    private record Measured(long statements, String body) {
    }

    private Measured measure(String path) throws Exception {
        String token = tokens.issue(users.findByEmail(DemoCast.ALEX.email()).orElseThrow());
        mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andExpect(status().isOk());
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        String body = mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new Measured(stats.getPrepareStatementCount(), body);
    }

    // Before: 77 statements for the finished league and 101 for the live one (three per team and month).
    @Test
    void standingsTakeAFixedNumberOfQueriesAndScoreAsBefore() throws Exception {
        for (String name : List.of(DemoDataSeeder.FINISHED_LEAGUE, DemoDataSeeder.LIVE_LEAGUE)) {
            League league = league(name);
            Measured standings = measure("/leagues/" + league.getId() + "/standings");
            assertTrue(standings.statements() <= 7, name + ": " + standings.statements() + " statements");

            List<Map<String, Object>> rows = JsonPath.read(standings.body(), "$");
            assertEquals(8, rows.size());
            for (Map<String, Object> row : rows) {
                long teamId = ((Number) row.get("teamId")).longValue();
                List<Number> monthly = JsonPath.read(standings.body(), "$[?(@.teamId == " + teamId + ")].monthly[*]");
                assertEquals(3, monthly.size());
                for (int month = 0; month < monthly.size(); month++) {
                    assertEquals(pointsTheOldWay(league, teamId, month, false), monthly.get(month).doubleValue(), 1e-9);
                }
                if (league.getStatus() == LeagueStatus.IN_SEASON) {
                    assertEquals(pointsTheOldWay(league, teamId, league.getCurrentMonth(), true),
                            ((Number) row.get("live")).doubleValue(), 1e-9);
                }
            }
        }
    }

    // Before: 11 statements for four leagues (three more for each league).
    @Test
    void theLeagueListTakesAFixedNumberOfQueriesAndShowsTheSameCards() throws Exception {
        Measured list = measure("/leagues");
        assertTrue(list.statements() <= 6, list.statements() + " statements");

        for (League league : leagues.all()) {
            String card = "$[?(@.id == " + league.getId() + ")]";
            Team mine = teams.findByLeagueIdAndOwnerEmailIgnoreCase(league.getId(), DemoCast.ALEX.email()).orElse(null);
            long accepted = leagues.seatedTeams(league.getId()).stream().filter(team -> !team.isBot()).count();
            assertEquals(List.of((int) accepted), JsonPath.read(list.body(), card + ".acceptedCount"));
            assertEquals(Collections.singletonList(mine == null ? null : mine.getName()),
                    JsonPath.read(list.body(), card + ".myTeamName"));
            String champion = trophies.findByLeagueId(league.getId()).map(Trophy::getTeamName).orElse(null);
            assertEquals(Collections.singletonList(champion), JsonPath.read(list.body(), card + ".champion"));
        }
    }

    // Before: one more statement per human team, to find each owner's user id.
    @Test
    void aLeaguePageFindsEveryOwnerInOneQuery() throws Exception {
        League finished = league(DemoDataSeeder.FINISHED_LEAGUE);
        Measured summary = measure("/leagues/" + finished.getId());
        assertTrue(summary.statements() <= 10, summary.statements() + " statements");

        for (Team team : leagues.seatedTeams(finished.getId())) {
            List<Object> ownerId = JsonPath.read(summary.body(), "$.teams[?(@.id == " + team.getId() + ")].ownerId");
            Object expected = team.getOwnerEmail() == null ? null
                    : users.findByEmail(team.getOwnerEmail()).orElseThrow().getId();
            assertEquals(expected == null ? null : ((Number) expected).longValue(),
                    ownerId.get(0) == null ? null : ((Number) ownerId.get(0)).longValue());
        }
    }

    @Test
    void liveScoresStayWithinAFewQueries() throws Exception {
        Measured live = measure("/leagues/" + league(DemoDataSeeder.LIVE_LEAGUE).getId() + "/live");
        assertTrue(live.statements() <= 9, live.statements() + " statements");
        assertEquals(6, ((List<?>) JsonPath.read(live.body(), "$")).size());
    }

    // The scoring as SeasonService did it before, one team and month at a time.
    private double pointsTheOldWay(League league, long teamId, int month, boolean live) {
        Map<String, Integer> roster = new HashMap<>();
        for (DraftPick pick : draftPicks.findByTeamIdOrderByOverallAsc(teamId)) {
            roster.put(pick.getTicker(), pick.getStockId());
        }
        Map<String, BigDecimal> snapshot = new HashMap<>();
        for (PriceSnapshot snap : snapshots.findByLeagueId(league.getId())) {
            snapshot.put(snap.getStockId() + "|" + snap.getMonthIndex(), snap.effective());
        }
        Map<Integer, BigDecimal> latest = new HashMap<>();
        for (DailyPrice price : prices.findLatestForEachStock()) {
            latest.put(price.getStockId(), price.getClosePrice());
        }
        double total = 0;
        for (CallPick pick : callPicks.findByTeamIdAndMonthIndex(teamId, month)) {
            Integer stockId = roster.get(pick.getTicker());
            BigDecimal start = stockId == null ? null : snapshot.get(stockId + "|" + (month - 1));
            BigDecimal end = stockId == null ? null : live ? latest.get(stockId) : snapshot.get(stockId + "|" + month);
            if (start != null && end != null && start.signum() != 0) {
                total += Scoring.points(end.doubleValue() / start.doubleValue() - 1, pick.getDirection(), pick.isLevered());
            }
        }
        return total;
    }
}
