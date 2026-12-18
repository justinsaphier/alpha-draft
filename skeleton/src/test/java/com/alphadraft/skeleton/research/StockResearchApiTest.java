package com.alphadraft.skeleton.research;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.dev.DemoCast;
import com.alphadraft.skeleton.dev.DemoDataSeeder;
import com.alphadraft.skeleton.league.CallPick;
import com.alphadraft.skeleton.league.CallPickRepository;
import com.alphadraft.skeleton.league.DraftPick;
import com.alphadraft.skeleton.league.DraftPickRepository;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueService;
import com.alphadraft.skeleton.league.SeasonService;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.price.PriceRefreshFinished;
import com.alphadraft.skeleton.repository.StockRepository;
import com.alphadraft.skeleton.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// The stock research endpoints on the dev demo data: 503 stocks with a year of simulated closes, a
// finished league and a live one.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:stock-research-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
            + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
    "spring.jpa.properties.hibernate.generate_statistics=true",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000",
    // Even with a key in the environment, the dev profile has no news source.
    "finnhub.api-key=a-key-that-must-not-be-used",
    "app.news.enabled=true"
})
@ActiveProfiles("dev")
@AutoConfigureMockMvc
class StockResearchApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired TokenService tokens;
    @Autowired UserRepository users;
    @Autowired LeagueService leagues;
    @Autowired SeasonService season;
    @Autowired DraftPickRepository draftPicks;
    @Autowired CallPickRepository callPicks;
    @Autowired StockRepository stocks;
    @Autowired StockStatsService stats;
    @Autowired ApplicationEventPublisher events;
    @Autowired EntityManagerFactory entityManagerFactory;
    @Autowired JdbcTemplate jdbc;

    private String bearer(String email) {
        return "Bearer " + tokens.issue(users.findByEmail(email).orElseThrow());
    }

    private ResultActions getAs(DemoCast.Player player, String path) throws Exception {
        return mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(player.email())));
    }

    private League league(String name) {
        return leagues.all().stream().filter(l -> l.getName().equals(name)).findFirst().orElseThrow();
    }

    private String body(ResultActions result) throws Exception {
        return result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private StockStatsService.StatsRow row(String ticker) {
        return stats.all().stream().filter(r -> r.ticker().equals(ticker)).findFirst().orElseThrow();
    }

    private static double number(String json, String path) {
        return JsonPath.<Number>read(json, path).doubleValue();
    }

    @Test
    void everyEndpointNeedsASignedInUser() throws Exception {
        for (String path : List.of("/stocks/stats", "/stocks/AAPL/card", "/stocks/AAPL/history", "/stocks/AAPL/news",
                "/leagues/1/stocks/AAPL")) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void statsCoverTheWholePoolInAFewQueriesAndAgreeWithEachStocksCard() throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        List<StockStatsService.StatsRow> rows = List.of();
        long fewest = Long.MAX_VALUE;
        // The counter covers every thread, and the live price book loads in the background. That can
        // only add to a count, so the lowest of a few is this service's own.
        for (int attempt = 0; attempt < 3; attempt++) {
            stats.invalidate();
            statistics.clear();
            rows = stats.all();
            fewest = Math.min(fewest, statistics.getPrepareStatementCount());
        }
        assertEquals(4, fewest);
        assertEquals(stocks.findAll().size(), rows.size());

        for (String ticker : List.of("AAPL", "BRK.B", "ZTS")) {
            StockStatsService.StatsRow row = row(ticker);
            String card = body(getAs(DemoCast.ALEX, "/stocks/" + ticker + "/card"));
            assertEquals(row.week(), number(card, "$.recentAction.week"), 1e-9);
            assertEquals(row.month(), number(card, "$.recentAction.month"), 1e-9);
            assertEquals(row.threeMonth(), number(card, "$.recentAction.threeMonth"), 1e-9);
            assertEquals(row.ytd(), number(card, "$.recentAction.ytd"), 1e-9);
            assertEquals(true, JsonPath.read(card, "$.recentAction.fullYear"));
        }
        mockMvc.perform(get("/stocks/stats").header(HttpHeaders.AUTHORIZATION, bearer(DemoCast.ALEX.email())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(rows.size()));
    }

    @Test
    void statsAreKeptUntilAPriceRefreshFinishes() {
        double before = row("MMM").month();
        int id = row("MMM").stockId();
        jdbc.update("update daily_prices set close_price = close_price * 2 where stock_id = ? and trade_date = "
                + "(select max(trade_date) from daily_prices where stock_id = ?)", id, id);
        assertEquals(before, row("MMM").month());

        events.publishEvent(new PriceRefreshFinished(1));
        assertNotEquals(before, row("MMM").month());
        assertEquals((1 + before / 100) * 2, 1 + row("MMM").month() / 100, 1e-4);
    }

    @Test
    void historyCoversEachRangeAndMatchesTheReturnForIt() throws Exception {
        String month = body(getAs(DemoCast.ALEX, "/stocks/aapl/history?range=1m"));
        assertEquals("AAPL", JsonPath.read(month, "$.ticker"));
        assertEquals(row("AAPL").month(), number(month, "$.change"), 1e-9);

        getAs(DemoCast.ALEX, "/stocks/AAPL/history?range=1Y").andExpect(status().isOk())
                .andExpect(jsonPath("$.closes.length()").value(greaterThan(250)));
        getAs(DemoCast.ALEX, "/stocks/AAPL/history?range=ALL").andExpect(jsonPath("$.closes.length()").value(greaterThan(270)));
        getAs(DemoCast.ALEX, "/stocks/AAPL/history?range=5Y").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The range must be 1M, 3M, 6M, 1Y or ALL."));
        getAs(DemoCast.ALEX, "/stocks/NOPE/history").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("NOPE is not in the stock pool."));
    }

    @Test
    void theCardHasTheCompanyTheChartAndNeverInventsNews() throws Exception {
        getAs(DemoCast.ALEX, "/stocks/BRK.B/card").andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.blurb").value(containsString("Berkshire Hathaway")))
                .andExpect(jsonPath("$.profile.blurbSource").value("wikipedia"))
                .andExpect(jsonPath("$.profile.blurbSourceUrl").value("https://en.wikipedia.org/wiki/Berkshire_Hathaway"))
                .andExpect(jsonPath("$.profile.blurbLicense").value("CC BY-SA 4.0"))
                .andExpect(jsonPath("$.sparkline.length()").value(greaterThan(55)))
                .andExpect(jsonPath("$.recentAction.summary").value(containsString("over the past month")))
                .andExpect(jsonPath("$.newsAvailable").value(false))
                .andExpect(jsonPath("$.headlines.length()").value(0))
                .andExpect(jsonPath("$.moreNewsUrl").value("https://finance.yahoo.com/quote/BRK-B/news"))
                .andExpect(jsonPath("$.league").value(nullValue()));
        // AES has left the index, so Wikipedia's list no longer says which article is its own.
        getAs(DemoCast.ALEX, "/stocks/AES/card").andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.blurb").value(nullValue()))
                .andExpect(jsonPath("$.name").value(containsString("AES")));
        getAs(DemoCast.ALEX, "/stocks/AAPL/news").andExpect(status().isOk())
                .andExpect(jsonPath("$.newsAvailable").value(false));
    }

    @Test
    void anAdminCanRewriteABlurbAndGoBack() throws Exception {
        String path = "/admin/stocks/nvda/blurb";
        String body = "{\"blurb\":\"  Makes the chips   behind the AI boom. \"}";
        mockMvc.perform(put(path).header(HttpHeaders.AUTHORIZATION, bearer(DemoCast.ALEX.email()))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        String admin = bearer("admin@alphadraft.test");
        mockMvc.perform(put(path).header(HttpHeaders.AUTHORIZATION, admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"blurb\":\" \"}")).andExpect(status().isBadRequest());
        mockMvc.perform(put(path).header(HttpHeaders.AUTHORIZATION, admin).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk());

        getAs(DemoCast.ALEX, "/stocks/NVDA/card")
                .andExpect(jsonPath("$.profile.blurb").value("Makes the chips behind the AI boom."))
                .andExpect(jsonPath("$.profile.blurbSource").value("admin"))
                .andExpect(jsonPath("$.profile.blurbSourceUrl").value(nullValue()));

        mockMvc.perform(delete(path).header(HttpHeaders.AUTHORIZATION, admin)).andExpect(status().isOk());
        getAs(DemoCast.ALEX, "/stocks/NVDA/card").andExpect(jsonPath("$.profile.blurbSource").value("wikipedia"));
    }

    @Test
    void aMemberSeesWhoOwnsAStockAndHowItWasCalledInMonthsThatHaveLocked() throws Exception {
        League live = league(DemoDataSeeder.LIVE_LEAGUE);
        long blake = leagues.teamOf(live.getId(), DemoCast.BLAKE.email()).orElseThrow().getId();
        List<CallPick> nextCalls = callPicks.findByTeamIdAndMonthIndex(blake, live.getCurrentMonth() + 1);
        assertFalse(nextCalls.isEmpty(), "Blake has sent next month's calls");
        // One Blake keeps next month: the demo trade sends another one away.
        DraftPick pick = draftPicks.findByTeamIdOrderByOverallAsc(blake).stream()
                .filter(drafted -> nextCalls.stream().anyMatch(call -> call.getTicker().equals(drafted.getTicker())))
                .findFirst().orElseThrow();

        String path = "/leagues/" + live.getId() + "/stocks/" + pick.getTicker();
        for (DemoCast.Player viewer : List.of(DemoCast.ALEX, DemoCast.BLAKE)) {
            String stock = body(getAs(viewer, path));
            assertEquals(blake, (long) number(stock, "$.ownership.owner.teamId"));
            assertEquals(viewer == DemoCast.BLAKE, JsonPath.read(stock, "$.ownership.owner.mine"));
            assertEquals(pick.getRound(), (int) number(stock, "$.ownership.drafted.round"));
            assertEquals(false, JsonPath.read(stock, "$.ownership.canAdd"));
            // Three finished months and the live one; next month's calls stay hidden.
            List<Map<String, Object>> months = JsonPath.read(stock, "$.months");
            assertEquals(live.getCurrentMonth() + 1, months.size());
            assertEquals("LIVE", months.get(months.size() - 1).get("state"));
            for (int month = 0; month < months.size(); month++) {
                CallPick call = callPicks.findByTeamIdAndMonthIndex(blake, month).stream()
                        .filter(c -> c.getTicker().equals(pick.getTicker())).findFirst().orElseThrow();
                assertEquals(call.getDirection(), JsonPath.read(stock, "$.months[" + month + "].call.direction"));
                assertNotNull(JsonPath.read(stock, "$.months[" + month + "].call.points"));
            }
        }
    }

    // The numbers on the stock page are the ones the standings are made of.
    @Test
    void aTeamsPointsForTheLiveMonthAddUpToItsScore() throws Exception {
        League live = league(DemoDataSeeder.LIVE_LEAGUE);
        long alex = leagues.teamOf(live.getId(), DemoCast.ALEX.email()).orElseThrow().getId();
        double total = 0;
        for (DraftPick pick : draftPicks.findByTeamIdOrderByOverallAsc(alex)) {
            String stock = body(getAs(DemoCast.ALEX, "/leagues/" + live.getId() + "/stocks/" + pick.getTicker()));
            total += number(stock, "$.months[" + live.getCurrentMonth() + "].call.points");
        }
        double score = season.standings(live.getId()).stream().filter(r -> r.teamId() == alex).findFirst().orElseThrow().live();
        assertEquals(score, total, 1e-6);
    }

    @Test
    void anAvailableStockStillShowsItsMonthsAndCanBeAdded() throws Exception {
        League live = league(DemoDataSeeder.LIVE_LEAGUE);
        List<Integer> taken = draftPicks.findByLeagueIdOrderByOverallAsc(live.getId()).stream().map(DraftPick::getStockId).toList();
        Stock free = stocks.findAll().stream().filter(s -> !taken.contains(s.getId())).findFirst().orElseThrow();
        String stock = body(getAs(DemoCast.ALEX, "/leagues/" + live.getId() + "/stocks/" + free.getTicker()));
        assertEquals(true, JsonPath.read(stock, "$.ownership.available"));
        assertEquals(true, JsonPath.read(stock, "$.ownership.canAdd"));
        assertNull(JsonPath.read(stock, "$.ownership.drafted"));
        assertNotNull(JsonPath.read(stock, "$.months[0].returnPct"));
        assertNull(JsonPath.read(stock, "$.months[0].call"));

        // A finished league's rosters are closed.
        League finished = league(DemoDataSeeder.FINISHED_LEAGUE);
        assertEquals(false, JsonPath.read(body(getAs(DemoCast.ALEX, "/stocks/" + free.getTicker() + "/card?leagueId="
                + finished.getId())), "$.league.canAdd"));
    }

    @Test
    void outsidersGetNoLeagueInformation() throws Exception {
        League live = league(DemoDataSeeder.LIVE_LEAGUE);
        getAs(DemoCast.FINLEY, "/leagues/" + live.getId() + "/stocks/AAPL").andExpect(status().isForbidden());
        getAs(DemoCast.FINLEY, "/stocks/AAPL/card?leagueId=" + live.getId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.league").value(nullValue()));
        getAs(DemoCast.ALEX, "/leagues/99999/stocks/AAPL").andExpect(status().isNotFound());
    }
}
