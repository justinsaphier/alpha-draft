package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// The league home's endpoints: the scoreboard (and what it keeps secret), the activity feed, the chat,
// and the extra columns of the standings.
@AutoConfigureMockMvc
class LeagueHomeApiTest extends MovesTestBase {

    private static final String OUTSIDER = "outsider@moves.test";
    private static final String ADMIN = "boss@moves.test";

    private static int testsRun;

    @Autowired MockMvc mockMvc;
    @Autowired TokenService tokens;
    @Autowired UserRepository users;
    @Autowired LeagueMessageRepository messages;
    @Autowired LeagueDeletionService deletion;
    @Autowired LeagueMembershipService membership;

    @BeforeEach
    void accounts() {
        for (String email : List.of(ALICE, BOB, CAROL, OUTSIDER, ADMIN)) {
            if (!users.existsByEmail(email)) {
                users.save(new User(email, "hash", email.equals(ADMIN) ? Role.ADMIN : Role.PLAYER));
            }
        }
        League current = league.league(id);
        current.setCommissionerEmail(CAROL);
        leagues.save(current);
        // The rate limiter outlives a test while the clock starts over, so each test gets its own minutes.
        clock.advance(Duration.ofMinutes(5L * ++testsRun));
    }

    @Autowired LeagueRepository leagues;

    private MockHttpServletResponse send(String email, MockHttpServletRequestBuilder request) throws Exception {
        if (email != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.issue(users.findByEmail(email).orElseThrow()));
        }
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private String read(String email, String path) throws Exception {
        MockHttpServletResponse response = send(email, get("/leagues/" + id + path));
        assertEquals(200, response.getStatus(), response.getContentAsString());
        return response.getContentAsString();
    }

    private MockHttpServletResponse say(String email, String body) throws Exception {
        return send(email, post("/leagues/" + id + "/messages").contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"" + body + "\"}"));
    }

    private static long idOf(MockHttpServletResponse response) throws Exception {
        return ((Number) JsonPath.read(response.getContentAsString(), "$.id")).longValue();
    }

    private void closeMonth(String lastDay, String evening, Map<String, String> closes) {
        prices(LocalDate.parse(lastDay), closes);
        clock.set(evening);
        season.finalizeMonth(id);
    }

    // Scoreboard

    @Test
    void beforeTheMonthLocksNobodySeesAnyCalls() throws Exception {
        saveCalls(ALICE, 0, held(alice, 1), held(alice, 2));
        for (String viewer : List.of(ALICE, BOB, OUTSIDER, ADMIN)) {
            String board = read(viewer, "/scoreboard");
            assertFalse((Boolean) JsonPath.read(board, "$.locked"));
            assertEquals(6, ((List<?>) JsonPath.read(board, "$.teams")).size());
            assertTrue(((List<?>) JsonPath.read(board, "$.teams[?(@.positions)]")).stream()
                    .allMatch(team -> ((Map<?, ?>) team).get("positions") == null), board);
            assertFalse(board.contains("SHORT"));
            assertFalse(board.contains(held(alice, 2) + "\""));
            assertEquals(List.of("SUBMITTED"), JsonPath.read(board, "$.teams[?(@.teamId == " + alice.getId() + ")].calls"));
            assertEquals(List.of("OPEN"), JsonPath.read(board, "$.teams[?(@.teamId == " + bob.getId() + ")].calls"));
        }
    }

    @Test
    void nextMonthsCallsStaySecretWhileThisMonthIsLive() throws Exception {
        startSeason();
        saveCalls(ALICE, 1, held(alice, 1), held(alice, 1), held(alice, 2), held(alice, 3));
        String board = read(BOB, "/scoreboard");
        assertEquals(0, (Integer) JsonPath.read(board, "$.month"));
        List<String> directions = JsonPath.read(board, "$.teams[?(@.teamId == " + alice.getId() + ")].positions[*].direction");
        assertEquals(List.of("LONG", "LONG", "LONG", "LONG", "LONG", "LONG"), directions);
    }

    @Test
    void aLiveMonthIsScoredLikeTheStandingsAndRanked() throws Exception {
        String star = held(alice, 1);
        String dud = held(bob, 2);
        saveCalls(ALICE, 0, star);
        saveCalls(BOB, 0, held(bob, 1));
        startSeason();
        prices(LocalDate.of(2027, 1, 15), Map.of(star, "110", dud, "95"));

        String board = read(OUTSIDER, "/scoreboard");
        assertTrue((Boolean) JsonPath.read(board, "$.live"));
        String first = "$.teams[0]";
        assertEquals(alice.getId(), ((Number) JsonPath.read(board, first + ".teamId")).longValue());
        assertEquals(1, (Integer) JsonPath.read(board, first + ".rank"));
        assertEquals(20.0, ((Number) JsonPath.read(board, first + ".monthPoints")).doubleValue(), 1e-9);
        assertEquals(20.0, ((Number) JsonPath.read(board, first + ".seasonPoints")).doubleValue(), 1e-9);
        assertEquals(users.findByEmail(ALICE).orElseThrow().getId(), ((Number) JsonPath.read(board, first + ".ownerId")).longValue());
        assertEquals(List.of(true), JsonPath.read(board, first + ".positions[?(@.ticker == '" + star + "')].levered"));
        List<Number> bobs = JsonPath.read(board, "$.teams[?(@.teamId == " + bob.getId() + ")].monthPoints");
        assertEquals(-5.0, bobs.get(0).doubleValue(), 1e-9);
        assertEquals(List.of("CARRIED_OVER"), JsonPath.read(board, "$.teams[?(@.teamId == " + carol.getId() + ")].calls"));
        assertEquals(List.of("BOT"), JsonPath.read(board, "$.teams[?(@.teamId == " + bot().getId() + ")].calls"));

        String standings = read(OUTSIDER, "/standings");
        for (long team : List.of(alice.getId(), bob.getId(), bot().getId())) {
            List<Number> shown = JsonPath.read(board, "$.teams[?(@.teamId == " + team + ")].monthPoints");
            List<Number> live = JsonPath.read(standings, "$[?(@.teamId == " + team + ")].live");
            assertEquals(live.get(0).doubleValue(), shown.get(0).doubleValue(), 1e-9);
        }
    }

    @Test
    void theScoreboardNeedsASignInAndALeague() throws Exception {
        assertTrue(List.of(401, 403).contains(send(null, get("/leagues/" + id + "/scoreboard")).getStatus()));
        assertEquals(404, send(ALICE, get("/leagues/999999/scoreboard")).getStatus());
    }

    // Standings

    @Test
    void standingsRememberTheRankBeforeTheLastMonth() {
        String star = held(alice, 1);
        String late = held(bob, 1);
        saveCalls(ALICE, 0, star);
        saveCalls(BOB, 0, late);
        startSeason();
        closeMonth("2027-01-29", "2027-02-02T01:00:00Z", Map.of(star, "110"));
        SeasonService.StandingRow afterOne = standing(alice);
        assertEquals(1, afterOne.rank());
        assertNull(afterOne.previousRank(), "there is nothing to compare the first month with");
        assertEquals(20.0, afterOne.lastMonthPoints(), 1e-9);
        assertEquals(0, afterOne.bestMonth());

        closeMonth("2027-02-26", "2027-03-02T01:00:00Z", Map.of(star, "110", late, "130"));
        SeasonService.StandingRow aliceNow = standing(alice);
        SeasonService.StandingRow bobNow = standing(bob);
        assertEquals(1, bobNow.rank());
        assertEquals(1, aliceNow.previousRank());
        assertTrue(bobNow.previousRank() > 1);
        assertEquals(60.0, bobNow.lastMonthPoints(), 1e-9);
        assertEquals(1, bobNow.bestMonth());
        assertEquals(0, aliceNow.bestMonth());
    }

    @Test
    void tiesGoToTheEarlierTeamEveryTime() {
        startSeason();
        List<Long> order = season.standings(id).stream().map(SeasonService.StandingRow::teamId).toList();
        assertEquals(order.stream().sorted().toList(), order);
    }

    private SeasonService.StandingRow standing(Team team) {
        return season.standings(id).stream().filter(row -> row.teamId() == team.getId()).findFirst().orElseThrow();
    }

    // Activity

    @Test
    void theFeedIsForMembersAndManagers() throws Exception {
        assertEquals(403, send(OUTSIDER, get("/leagues/" + id + "/activity")).getStatus());
        for (String viewer : List.of(ALICE, CAROL, ADMIN)) {
            assertEquals(200, send(viewer, get("/leagues/" + id + "/activity")).getStatus());
        }
    }

    @Test
    void playersDoNotSeeRequestsSavedCallsOrPriceCorrections() throws Exception {
        saveCalls(ALICE, 0, held(alice, 1));
        calls.submit(id, ALICE, 0);
        startSeason();
        season.overridePrice(id, held(alice, 1), 0, new java.math.BigDecimal("123.45"));

        String forBob = read(BOB, "/activity?limit=50");
        List<String> types = JsonPath.read(forBob, "$.events[*].type");
        assertFalse(types.contains("REQUEST"));
        assertFalse(forBob.contains(" saved "));
        assertTrue(forBob.contains("alice locked in their Jan 2027 calls"));
        assertTrue(forBob.contains("The commissioner corrected a closing price"));
        assertFalse(forBob.contains("123.45"));

        String forCarol = read(CAROL, "/activity?limit=50");
        assertTrue(((List<String>) JsonPath.read(forCarol, "$.events[*].type")).contains("REQUEST"));
        assertTrue(forCarol.contains("123.45"));
        assertFalse(forCarol.contains(" saved "));
    }

    @Test
    void theFeedPagesWithoutGapsOrRepeats() throws Exception {
        List<Integer> all = JsonPath.read(read(ALICE, "/activity?limit=50"), "$.events[*].id");
        List<Integer> paged = new java.util.ArrayList<>();
        String path = "/activity?limit=7";
        while (true) {
            String page = read(ALICE, path);
            List<Integer> ids = JsonPath.read(page, "$.events[*].id");
            paged.addAll(ids);
            if (!(Boolean) JsonPath.read(page, "$.hasMore")) {
                break;
            }
            path = "/activity?limit=7&before=" + ids.get(ids.size() - 1);
        }
        assertTrue(paged.size() >= all.size());
        assertEquals(all, paged.subList(0, all.size()));
        assertEquals(paged.size(), paged.stream().distinct().count());
        assertEquals(List.of(), JsonPath.read(read(ALICE, "/activity?before=999999999"), "$.events"));
    }

    @Test
    void theBellCoversOnlyTheCallersLeagues() throws Exception {
        // The newest event of all, since other tests leave Alice in leagues with later news.
        java.time.Instant now = clock.instant();
        clock.advance(Duration.ofDays(3650));
        league.log(id, "CALLS", "alice confirmed Jan 2027 calls");
        clock.set(now.toString());
        String mine = send(ALICE, get("/leagues/activity")).getContentAsString();
        assertTrue(((List<Integer>) JsonPath.read(mine, "$[*].leagueId")).contains(id));
        assertTrue(((List<?>) JsonPath.read(mine, "$[?(@.mine == true && @.teamId != null)]")).size() > 0);
        assertEquals("[]", send(OUTSIDER, get("/leagues/activity")).getContentAsString());
        assertTrue(read(ALICE, "/activity?limit=50").contains("\"PICK\""));
        assertTrue(!mine.contains("\"PICK\""), "a draft's picks would fill the bell");
    }

    // Chat

    @Test
    void onlyPlayersOfTheLeagueCanReadAndWrite() throws Exception {
        assertEquals(403, send(OUTSIDER, get("/leagues/" + id + "/messages")).getStatus());
        assertEquals(403, say(OUTSIDER, "let me in").getStatus());
        assertEquals(403, say(ADMIN, "no team here").getStatus());
        assertTrue(List.of(401, 403).contains(say(null, "hello").getStatus()));
        assertEquals(201, say(ALICE, "hello").getStatus());
        assertFalse((Boolean) JsonPath.read(read(ADMIN, "/messages"), "$.canPost"));
        assertEquals(List.of("hello"), JsonPath.read(read(BOB, "/messages"), "$.messages[*].body"));
    }

    @Test
    void messagesComeBackAsTypedAndSinceAnId() throws Exception {
        long first = idOf(say(ALICE, "  <b>hi</b> & bye  "));
        say(BOB, "one\\n\\n\\n\\ntwo\\u0000\\u202e");
        String all = read(ALICE, "/messages");
        assertEquals(List.of("<b>hi</b> & bye", "one\n\ntwo"), JsonPath.read(all, "$.messages[*].body"));
        assertEquals(List.of(true, false), JsonPath.read(all, "$.messages[*].mine"));
        assertEquals(List.of("bob"), JsonPath.read(read(ALICE, "/messages?after=" + first), "$.messages[*].teamName"));
    }

    @Test
    void emptyLongAndTooManyMessagesAreRefused() throws Exception {
        assertEquals(400, say(ALICE, "   ").getStatus());
        assertEquals(400, say(ALICE, "x".repeat(501)).getStatus());
        for (int i = 0; i < LeagueChatService.PER_MINUTE; i++) {
            assertEquals(201, say(ALICE, i == 0 ? "x".repeat(500) : "spam " + i).getStatus());
        }
        assertEquals(429, say(ALICE, "one too many").getStatus());
        assertEquals(201, say(BOB, "others can still talk").getStatus());
        clock.advance(Duration.ofSeconds(61));
        assertEquals(201, say(ALICE, "back again").getStatus());
    }

    @Test
    void longChatsComeInPages() throws Exception {
        for (int i = 0; i < 60; i++) {
            messages.save(new LeagueMessage(id, alice.getId(), "m" + i, clock.instant()));
        }
        String latest = read(BOB, "/messages");
        List<Integer> ids = JsonPath.read(latest, "$.messages[*].id");
        assertEquals(50, ids.size());
        assertTrue((Boolean) JsonPath.read(latest, "$.hasMore"));
        assertEquals("m59", JsonPath.read(latest, "$.messages[49].body"));
        String earlier = read(BOB, "/messages?before=" + ids.get(0));
        assertEquals(10, ((List<?>) JsonPath.read(earlier, "$.messages")).size());
        assertFalse((Boolean) JsonPath.read(earlier, "$.hasMore"));
    }

    @Test
    void youDeleteYourOwnAndManagersDeleteAny() throws Exception {
        long hers = idOf(say(ALICE, "mine"));
        long other = idOf(say(ALICE, "also mine"));
        long third = idOf(say(ALICE, "still mine"));
        String path = "/leagues/" + id + "/messages/";
        assertEquals(403, send(BOB, delete(path + hers)).getStatus());
        assertEquals(403, send(OUTSIDER, delete(path + hers)).getStatus());
        assertEquals(204, send(ALICE, delete(path + hers)).getStatus());
        assertEquals(204, send(CAROL, delete(path + other)).getStatus());
        assertEquals(204, send(ADMIN, delete(path + third)).getStatus());
        assertEquals(404, send(ALICE, delete(path + hers)).getStatus());

        int elsewhere = id;
        long kept = idOf(say(ALICE, "kept"));
        draftLeague(3);
        assertEquals(404, send(CAROL, delete("/leagues/" + id + "/messages/" + kept)).getStatus(), "another league's message");
        assertTrue(messages.existsByLeagueId(elsewhere));
    }

    @Test
    void messagesGoWithTheLeagueAndWithATeamThatLeaves() throws Exception {
        say(ALICE, "soon gone");
        deletion.delete(id, "Moves League");
        assertFalse(messages.existsByLeagueId(id));

        int open = league.create(new LeagueService.Settings("Open League", 6, null, "2027-01", 90, 3)).getId();
        league.accept(open, league.join(open, ALICE, "alice").getId());
        messages.save(new LeagueMessage(open, league.teamOf(open, ALICE).orElseThrow().getId(), "bye", clock.instant()));
        assertNotNull(league.teamOf(open, ALICE).orElseThrow());
        membership.leave(open, ALICE);
        assertFalse(messages.existsByLeagueId(open));
    }
}
