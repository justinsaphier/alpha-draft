package com.alphadraft.skeleton.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.league.CallService;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueAudit;
import com.alphadraft.skeleton.league.LeagueService;
import com.alphadraft.skeleton.league.LeagueStatus;
import com.alphadraft.skeleton.league.SeasonService;
import com.alphadraft.skeleton.league.Team;
import com.alphadraft.skeleton.league.TeamStatus;
import com.alphadraft.skeleton.league.TrophyRepository;
import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.notification.NotificationEmailRepository;
import com.alphadraft.skeleton.notification.NotificationPreferences;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// Boots the dev profile on an empty in-memory H2 (PostgreSQL mode, as in dev) and checks the demo
// leagues the seeder builds, through the same endpoints the frontend uses.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:demo-data-seeder-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
            + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
@ActiveProfiles("dev")
@AutoConfigureMockMvc
class DemoDataSeederTest {

    @Autowired MockMvc mockMvc;
    @Autowired NotificationPreferences notificationPreferences;
    @Autowired NotificationEmailRepository notificationEmails;
    @Autowired DemoDataSeeder seeder;
    @Autowired LeagueService leagues;
    @Autowired SeasonService season;
    @Autowired CallService calls;
    @Autowired UserRepository users;
    @Autowired TrophyRepository trophies;
    @Autowired DailyPriceRepository prices;
    @Autowired TokenService tokens;
    @Autowired DevClock clock;
    @Autowired DevPriceHistory history;
    @Autowired JdbcTemplate jdbc;

    private League league(String name) {
        return leagues.all().stream().filter(l -> l.getName().equals(name)).findFirst().orElseThrow();
    }

    private ResultActions getAs(DemoCast.Player player, String path) throws Exception {
        String token = tokens.issue(users.findByEmail(player.email()).orElseThrow());
        return mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    @Test
    void demoPlayersHaveEmailChoicesAndTheReplayedPastQueuesNoEmail() {
        assertEquals(3, notificationPreferences.of(DemoCast.BLAKE.email()).stream().filter(p -> p.enabled()).count());
        assertEquals(6, notificationPreferences.of(DemoCast.ALEX.email()).stream().filter(p -> p.enabled()).count());
        assertEquals(0, notificationEmails.count());
    }

    @Test
    void thereIsOneDemoLeagueInEachPhaseAndNoOtherLeague() {
        assertEquals(LeagueStatus.REGISTRATION, league(DemoDataSeeder.OPEN_LEAGUE).getStatus());
        assertEquals(LeagueStatus.DRAFTING, league(DemoDataSeeder.DRAFTING_LEAGUE).getStatus());
        assertEquals(LeagueStatus.IN_SEASON, league(DemoDataSeeder.LIVE_LEAGUE).getStatus());
        assertEquals(LeagueStatus.COMPLETE, league(DemoDataSeeder.FINISHED_LEAGUE).getStatus());
        assertEquals(4, leagues.all().size(), "the starter league became the open league");
        assertFalse(clock.isReplaying());
    }

    @Test
    void everyDemoAccountSignsInWithTheSharedPassword() throws Exception {
        for (DemoCast.Player player : DemoCast.PLAYERS) {
            User user = users.findByEmail(player.email()).orElseThrow();
            assertEquals(player.displayName(), user.getDisplayName());
            assertEquals(Role.PLAYER, user.getRole());
        }
        mockMvc.perform(post("/auth/signin").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alex@alphadraft.test\",\"password\":\"" + DemoCast.PASSWORD + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/auth/signin").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@alphadraft.test\",\"password\":\"" + DemoCast.PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
        assertEquals(DemoCast.ADMIN_NAME, users.findByEmail("admin@alphadraft.test").orElseThrow().getDisplayName());
    }

    @Test
    void theOpenLeagueHasSeatsLeftARequestWaitingAndADraftAboutADayAway() throws Exception {
        League open = league(DemoDataSeeder.OPEN_LEAGUE);
        assertEquals(3, leagues.teamsWithStatus(open.getId(), TeamStatus.ACCEPTED).size());
        List<Team> pending = leagues.teamsWithStatus(open.getId(), TeamStatus.PENDING);
        assertEquals(1, pending.size());
        assertEquals(DemoCast.EMERY.email(), pending.get(0).getOwnerEmail());
        Duration untilDraft = Duration.between(Instant.now(), open.getDraftAt());
        assertTrue(untilDraft.compareTo(Duration.ofHours(23)) > 0 && untilDraft.compareTo(Duration.ofHours(26)) < 0,
                "draft in " + untilDraft);
        getAs(DemoCast.ALEX, "/leagues/" + open.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRequest").doesNotExist())
                .andExpect(jsonPath("$.acceptedCount").value(3));
    }

    @Test
    void alexIsOnTheClockPartWayThroughRoundTwo() throws Exception {
        League drafting = league(DemoDataSeeder.DRAFTING_LEAGUE);
        String body = getAs(DemoCast.ALEX, "/leagues/" + drafting.getId() + "/draft")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myTurn").value(true))
                .andExpect(jsonPath("$.onTheClock").value(DemoCast.ALEX.teamName()))
                .andReturn().getResponse().getContentAsString();

        int overall = JsonPath.read(body, "$.currentOverall");
        assertTrue(overall > 9 && overall < 16, "pick " + overall);
        Instant until = Instant.parse(JsonPath.read(body, "$.onTheClockUntil"));
        Duration left = Duration.between(Instant.now(), until);
        assertTrue(left.compareTo(Duration.ofMinutes(40)) > 0 && left.compareTo(Duration.ofMinutes(61)) < 0,
                "time left " + left);
        List<String> eligible = JsonPath.read(body, "$.eligible[*].ticker");
        assertFalse(eligible.isEmpty());
        List<String> made = JsonPath.read(body, "$.picks[?(@.ticker != null)].ticker");
        assertEquals(overall - 1, made.size());
    }

    @Test
    void theLiveLeagueHasScoredMonthsLiveScoresAndCallsStillOwed() throws Exception {
        League live = league(DemoDataSeeder.LIVE_LEAGUE);
        assertEquals(3, live.getCurrentMonth());
        assertEquals(YearMonth.now(FakeClosingPriceProvider.MARKET_ZONE).minusMonths(3).toString(), live.getFirstMonth());

        String standings = getAs(DemoCast.ALEX, "/leagues/" + live.getId() + "/standings")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8))
                .andExpect(jsonPath("$[0].monthly.length()").value(3))
                .andReturn().getResponse().getContentAsString();
        List<Double> liveScores = JsonPath.read(standings, "$[*].live");
        assertTrue(liveScores.stream().allMatch(score -> score != null));
        List<Double> totals = JsonPath.read(standings, "$[*].total");
        assertTrue(totals.stream().distinct().count() > 4, "standings are spread out: " + totals);

        getAs(DemoCast.ALEX, "/leagues/" + live.getId() + "/live")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[0].livePrice").isNumber())
                .andExpect(jsonPath("$[0].startPrice").isNumber());

        long alexTeam = leagues.teamOf(live.getId(), DemoCast.ALEX.email()).orElseThrow().getId();
        long blakeTeam = leagues.teamOf(live.getId(), DemoCast.BLAKE.email()).orElseThrow().getId();
        assertFalse(calls.viewFor(live.getId(), DemoCast.ALEX.email(), alexTeam, 4).submitted());
        assertTrue(calls.viewFor(live.getId(), DemoCast.BLAKE.email(), blakeTeam, 4).submitted());
        long emeryTeam = leagues.teamOf(live.getId(), DemoCast.EMERY.email()).orElseThrow().getId();
        assertEquals("Locked automatically (calls carried over)",
                calls.viewFor(live.getId(), DemoCast.EMERY.email(), emeryTeam, 1).note());
    }

    @Test
    void theFinishedLeagueCrownedCasey() throws Exception {
        League finished = league(DemoDataSeeder.FINISHED_LEAGUE);
        assertEquals(DemoCast.CASEY.email(), trophies.findByLeagueId(finished.getId()).orElseThrow().getOwnerEmail());
        String cards = getAs(DemoCast.ALEX, "/leagues").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> champions = JsonPath.read(cards, "$[?(@.status == 'COMPLETE')].champion");
        assertEquals(List.of(DemoCast.CASEY.teamName()), champions);
        assertEquals(3, season.standings(finished.getId()).get(0).monthly().size());
    }

    // Dates come from the replayed clock: the finished season's log runs from months ago, in order.
    @Test
    void theLeagueLogsTellTheStoryInDateOrder() {
        League finished = league(DemoDataSeeder.FINISHED_LEAGUE);
        List<LeagueAudit> log = leagues.recentAudit(finished.getId());
        Instant newest = log.get(0).getAt();
        assertTrue(newest.isBefore(Instant.now().minus(Duration.ofDays(60))), "last entry " + newest);
        for (int i = 1; i < log.size(); i++) {
            assertFalse(log.get(i).getAt().isAfter(log.get(i - 1).getAt()));
        }
    }

    @Test
    void pricesRunUpToTheLastFinishedSession() {
        LocalDate expected = FakeClosingPriceProvider.lastCompletedSession(Instant.now());
        List<DailyPrice> latest = prices.findLatestForEachStock();
        assertTrue(latest.size() > 400);
        assertTrue(latest.stream().allMatch(price -> price.getTradeDate().equals(expected)), "expected " + expected);
    }

    // A laptop closed for a few days: the next start fills the missing sessions with the same closes.
    @Test
    void aLaterStartFillsTheDaysTheServerWasOff() {
        LocalDate newest = FakeClosingPriceProvider.lastCompletedSession(Instant.now());
        LocalDate gapStart = newest.minusDays(6);
        Long removed = jdbc.queryForObject("select count(*) from daily_prices where trade_date >= ?", Long.class, gapStart);
        String closeBefore = jdbc.queryForObject("select close_price from daily_prices where trade_date = ? and stock_id = "
                + "(select min(stock_id) from daily_prices)", String.class, newest);
        jdbc.update("delete from daily_prices where trade_date >= ?", gapStart);

        int added = history.catchUp();

        assertEquals(removed.intValue(), added);
        assertEquals(closeBefore, jdbc.queryForObject("select close_price from daily_prices where trade_date = ? and "
                + "stock_id = (select min(stock_id) from daily_prices)", String.class, newest));
    }

    @Test
    void startingAgainAddsNothing() {
        long users = this.users.count();
        Map<String, LeagueStatus> before = statuses();

        seeder.onReady();

        assertEquals(users, this.users.count());
        assertEquals(before, statuses());
    }

    private Map<String, LeagueStatus> statuses() {
        return leagues.all().stream().collect(java.util.stream.Collectors.toMap(League::getName, League::getStatus));
    }

    @Test
    void theAdminSeesEmeryWaiting() throws Exception {
        League open = league(DemoDataSeeder.OPEN_LEAGUE);
        User admin = users.findByEmail("admin@alphadraft.test").orElseThrow();
        String token = tokens.issue(admin);
        String body = mockMvc.perform(get("/admin/leagues/" + open.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertNotNull(body);
        assertTrue(body.contains(DemoCast.EMERY.teamName()));
    }
}
