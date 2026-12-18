package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.StockRepository;
import com.alphadraft.skeleton.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

// The draft room: a team's queue, the picks made from it, autodraft, and a draft starting while others
// are still joining.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:draft-room-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
@AutoConfigureMockMvc
class DraftRoomTest {

    @Autowired MockMvc mockMvc;
    @Autowired TokenService tokens;
    @Autowired UserRepository users;
    @Autowired LeagueService league;
    @Autowired LeagueDeletionService deletion;
    @Autowired DraftService draft;
    @Autowired DraftQueueService queues;
    @Autowired DraftPickRepository picks;
    @Autowired StockRepository stocks;
    @Autowired TransactionTemplate transactions;
    @Autowired JdbcTemplate jdbc;

    private String player() {
        return users.save(new User(UUID.randomUUID() + "@draft.test", "hash", Role.PLAYER)).getEmail();
    }

    private int leagueWith(String... emails) {
        int id = league.create(new LeagueService.Settings("Room", 6, null, "2099-01", 60, 3)).getId();
        for (String email : emails) {
            join(id, email);
        }
        return id;
    }

    private Team join(int id, String email) {
        return league.accept(id, league.join(id, email, "T " + email.substring(0, 8)).getId());
    }

    private ResultActions send(String method, int id, String path, String email, String body) throws Exception {
        String url = "/leagues/" + id + "/draft" + path;
        return mockMvc.perform((method.equals("PUT") ? put(url).contentType(MediaType.APPLICATION_JSON).content(body) : get(url))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.issue(users.findByEmail(email).orElseThrow())));
    }

    private DraftPick turn(int id) {
        return picks.findFirstByLeagueIdAndStockIdIsNullOrderByOverallAsc(id).orElseThrow();
    }

    // Tickers for a roster spot that nobody in the league has drafted.
    private List<String> free(int id, int spot) {
        List<String> taken = picks.findByLeagueIdOrderByOverallAsc(id).stream().map(DraftPick::getTicker).toList();
        return stocks.findAll().stream().filter(s -> RosterSpots.spotForSector(s.getSector()) == spot)
                .map(Stock::getTicker).filter(t -> !taken.contains(t)).toList();
    }

    private void expire(int id) {
        DraftPick turn = turn(id);
        turn.setDeadline(Instant.now().minusSeconds(1));
        picks.save(turn);
        assertTrue(draft.autoPickExpired(id));
    }

    private String lastPickLog(int id) {
        return league.recentAudit(id).stream().filter(a -> a.getAction().equals("PICK") && !a.getDetail().contains("(bot)"))
                .findFirst().orElseThrow().getDetail();
    }

    private static int refused(Runnable action) {
        return assertThrows(LeagueException.class, action::run).getStatus().value();
    }

    @Test
    void aQueueIsSavedInOrderBeforeTheDraftAndReplacedAsAWhole() throws Exception {
        String me = player();
        int id = leagueWith(me);
        send("GET", id, "/queue", me, null).andExpect(status().isOk()).andExpect(jsonPath("$.tickers").isEmpty());
        send("PUT", id, "/queue", me, "{\"tickers\":[\"MSFT\",\" jpm\",\"AAPL\",\"msft\"]}").andExpect(status().isOk())
                .andExpect(jsonPath("$.tickers[0]").value("MSFT")).andExpect(jsonPath("$.tickers[1]").value("JPM"))
                .andExpect(jsonPath("$.tickers[2]").value("AAPL")).andExpect(jsonPath("$.tickers.length()").value(3));
        send("PUT", id, "/queue", me, "{\"tickers\":[\"AAPL\",\"MSFT\"]}").andExpect(status().isOk());
        assertEquals(List.of("AAPL", "MSFT"), queues.view(id, me).tickers());
    }

    @Test
    void aBadQueueIsRefusedAndTheOldOneKept() throws Exception {
        String me = player();
        int id = leagueWith(me);
        queues.replace(id, me, List.of("AAPL"));
        send("PUT", id, "/queue", me, "{\"tickers\":[\"MSFT\",\"NOPE1\"]}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown ticker: NOPE1"));
        send("PUT", id, "/queue", me, "{}").andExpect(status().isBadRequest());
        send("PUT", id, "/queue", me, "{\"tickers\":[null]}").andExpect(status().isBadRequest());
        List<String> tooMany = stocks.findAll().stream().map(Stock::getTicker).limit(DraftQueueService.MAX_LENGTH + 1).toList();
        assertEquals(400, refused(() -> queues.replace(id, me, tooMany)));
        assertEquals(List.of("AAPL"), queues.view(id, me).tickers());
    }

    @Test
    void onlyAcceptedPlayersHaveAQueueAndItIsTheirOwn() throws Exception {
        String me = player();
        String friend = player();
        String waiting = player();
        int id = leagueWith(me, friend);
        league.join(id, waiting, "Waiting");
        queues.replace(id, me, List.of("AAPL"));
        for (String outsider : List.of(waiting, player())) {
            send("GET", id, "/queue", outsider, null).andExpect(status().isForbidden());
            send("PUT", id, "/queue", outsider, "{\"tickers\":[]}").andExpect(status().isForbidden());
            send("PUT", id, "/autodraft", outsider, "{\"enabled\":true}").andExpect(status().isForbidden());
        }
        send("GET", id, "/queue", friend, null).andExpect(jsonPath("$.tickers").isEmpty());
        mockMvc.perform(get("/leagues/" + id + "/draft/queue")).andExpect(status().isUnauthorized());
    }

    @Test
    void whenTimeRunsOutTheFirstQueuedStockForTheRoundIsDrafted() {
        String me = player();
        int id = leagueWith(me);
        draft.startDraft(id);
        String wanted = free(id, 1).get(3);
        // The bank is first in the queue, but round 1 picks technology.
        queues.replace(id, me, List.of("JPM", wanted, free(id, 1).get(4)));
        int overall = turn(id).getOverall();
        expire(id);

        assertEquals(wanted, picks.findByLeagueIdOrderByOverallAsc(id).get(overall - 1).getTicker());
        assertTrue(lastPickLog(id).endsWith("(queue)"), lastPickLog(id));
        assertTrue(lastPickLog(id).startsWith("Timer ran out: " + wanted));
        assertTrue(queues.view(id, me).tickers().stream().allMatch("JPM"::equals), "technology is filled, so it leaves the queue");
    }

    @Test
    void withNothingQueuedForTheRoundAnEligibleStockIsStillPicked() {
        String me = player();
        int id = leagueWith(me);
        draft.startDraft(id);
        queues.replace(id, me, List.of("XOM"));
        int overall = turn(id).getOverall();
        expire(id);
        assertNotNull(picks.findByLeagueIdOrderByOverallAsc(id).get(overall - 1).getTicker());
        assertFalse(lastPickLog(id).contains("("), lastPickLog(id));
    }

    @Test
    void aDraftedStockLeavesEveryQueueAndCannotBeQueuedAgain() {
        String one = player();
        String two = player();
        int id = leagueWith(one, two);
        draft.startDraft(id);
        Team first = league.teamOf(id, one).orElseThrow();
        String onClock = turn(id).getTeamId() == first.getId() ? one : two;
        String other = onClock.equals(one) ? two : one;
        String star = free(id, 1).get(0);
        String bank = free(id, 2).get(0);
        queues.replace(id, onClock, List.of(star, bank));
        queues.replace(id, other, List.of(star, bank));

        draft.pick(id, onClock, star);
        assertFalse(queues.view(id, other).tickers().contains(star));
        DraftQueueService.Queue again = queues.replace(id, other, List.of(star));
        assertEquals(List.of(), again.tickers());
        assertEquals(List.of(star), again.dropped());
    }

    @Test
    void autodraftPicksAtOnceAndFinishesTheDraftWithoutAnyone() throws Exception {
        String me = player();
        int id = leagueWith(me);
        draft.startDraft(id);
        String wanted = free(id, 1).get(2);
        queues.replace(id, me, List.of(wanted));
        int overall = turn(id).getOverall();

        send("PUT", id, "/autodraft", me, "{}").andExpect(status().isBadRequest());
        send("PUT", id, "/autodraft", me, "{\"enabled\":true}").andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));

        assertEquals(wanted, picks.findByLeagueIdOrderByOverallAsc(id).get(overall - 1).getTicker());
        assertTrue(lastPickLog(id).endsWith("(autodraft)"), lastPickLog(id));
        assertEquals(LeagueStatus.PRESEASON, league.league(id).getStatus());
        assertEquals(List.of(), queues.view(id, me).tickers());
        assertEquals(409, refused(() -> queues.replace(id, me, List.of("AAPL"))));
        assertEquals(409, refused(() -> draft.setAutodraft(id, me, false)));
    }

    @Test
    void autodraftSetBeforeTheDraftKeepsTheRoomMovingForTheOthers() {
        String away = player();
        String here = player();
        int id = leagueWith(away, here);
        draft.setAutodraft(id, away, true);
        draft.startDraft(id);
        long hereTeam = league.teamOf(id, here).orElseThrow().getId();
        assertEquals(hereTeam, turn(id).getTeamId());
        while (league.league(id).getStatus() == LeagueStatus.DRAFTING) {
            assertEquals(hereTeam, turn(id).getTeamId());
            draft.pick(id, here, free(id, turn(id).getSpotId()).get(0));
        }
    }

    @Test
    void autodraftCanBeTurnedOffAgain() {
        String me = player();
        int id = leagueWith(me);
        assertTrue(draft.setAutodraft(id, me, true));
        assertTrue(draft.setAutodraft(id, me, true));
        assertFalse(draft.setAutodraft(id, me, false));
        draft.startDraft(id);
        assertNotNull(turn(id).getDeadline());
    }

    @Test
    void theBoardSaysWhenYourNextPickIs() throws Exception {
        String me = player();
        String friend = player();
        int id = leagueWith(me, friend);
        send("GET", id, "", me, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.rounds.length()").value(6))
                .andExpect(jsonPath("$.rounds[1].label").value("Financials / Real Estate"))
                .andExpect(jsonPath("$.rounds[1].sectors.length()").value(2))
                .andExpect(jsonPath("$.serverTime").isString())
                .andExpect(jsonPath("$.pickSeconds").value(60))
                .andExpect(jsonPath("$.myAutodraft").value(false))
                .andExpect(jsonPath("$.myNextOverall").isEmpty())
                .andExpect(jsonPath("$.teamsInRoom.length()").value(1));
        draft.startDraft(id);
        DraftPick turn = turn(id);
        String onClock = turn.getTeamId() == league.teamOf(id, me).orElseThrow().getId() ? me : friend;
        String other = onClock.equals(me) ? friend : me;
        long otherTeam = league.teamOf(id, other).orElseThrow().getId();
        int next = picks.findByLeagueIdOrderByOverallAsc(id).stream()
                .filter(p -> p.getTeamId() == otherTeam && p.getStockId() == null).findFirst().orElseThrow().getOverall();
        send("GET", id, "", onClock, null).andExpect(jsonPath("$.myTurn").value(true))
                .andExpect(jsonPath("$.picksUntilMyTurn").value(0))
                .andExpect(jsonPath("$.myNextOverall").value(turn.getOverall()));
        send("GET", id, "", other, null).andExpect(jsonPath("$.myTurn").value(false))
                .andExpect(jsonPath("$.myNextOverall").value(next))
                .andExpect(jsonPath("$.picksUntilMyTurn").value(next - turn.getOverall()))
                .andExpect(jsonPath("$.teamsInRoom.length()").value(2));
        send("GET", id, "", player(), null).andExpect(jsonPath("$.myTeamId").isEmpty())
                .andExpect(jsonPath("$.teamsInRoom.length()").value(2));
    }

    // A player is being accepted while the draft starts: the start waits for them, then seats them.
    @Test
    void aPlayerJoiningAsTheDraftStartsGetsTheirSeat() throws Exception {
        int id = leagueWith(player());
        String late = player();
        CountDownLatch joined = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        CompletableFuture<Void> joining = CompletableFuture.runAsync(() -> transactions.executeWithoutResult(status -> {
            join(id, late);
            joined.countDown();
            try {
                commit.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
        assertTrue(joined.await(10, TimeUnit.SECONDS));
        CompletableFuture<Void> starting = CompletableFuture.runAsync(() -> draft.startDraft(id));
        assertThrows(TimeoutException.class, () -> starting.get(400, TimeUnit.MILLISECONDS), "the start waits for the join");
        commit.countDown();
        joining.get(10, TimeUnit.SECONDS);
        starting.get(10, TimeUnit.SECONDS);

        assertEquals(6, league.seatedTeams(id).size());
        long lateTeam = league.teamOf(id, late).orElseThrow().getId();
        assertEquals(6, picks.findByLeagueIdOrderByOverallAsc(id).stream().filter(p -> p.getTeamId() == lateTeam).count());
    }

    @Test
    void aDraftStartsOnlyOnceWhenTwoAskAtTheSameMoment() throws Exception {
        int id = leagueWith(player());
        List<CompletableFuture<Boolean>> starts = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            starts.add(CompletableFuture.supplyAsync(() -> {
                try {
                    draft.startDraft(id);
                    return true;
                } catch (LeagueException e) {
                    return false;
                }
            }));
        }
        int worked = 0;
        for (CompletableFuture<Boolean> start : starts) {
            worked += start.get(20, TimeUnit.SECONDS) ? 1 : 0;
        }
        assertEquals(1, worked);
        assertEquals(36, picks.findByLeagueIdOrderByOverallAsc(id).size());
    }

    @Test
    void deletingALeagueTakesItsQueuesAlong() {
        String me = player();
        int id = leagueWith(me);
        queues.replace(id, me, List.of("AAPL", "MSFT"));
        draft.setAutodraft(id, me, true);
        deletion.delete(id, "Room");
        assertEquals(0, jdbc.queryForObject("select count(*) from league_draft_queue where league_id = ?", Integer.class, id));
        assertEquals(0, jdbc.queryForObject("select count(*) from league_autodraft_teams where league_id = ?", Integer.class, id));
    }
}
