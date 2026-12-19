package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

// Starting a league, its invite link, and what happens to teams before the draft.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:invite-flow-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
@AutoConfigureMockMvc
class InviteFlowTest {

    @Autowired MockMvc mockMvc;
    @Autowired TokenService tokens;
    @Autowired UserRepository users;
    @Autowired LeagueService league;
    @Autowired LeagueRepository leagues;
    @Autowired InviteService invites;
    @Autowired LeagueMembershipService membership;
    @Autowired LeagueOverviewService overviews;
    @Autowired DraftService draft;
    @Autowired LeagueSeeder seeder;
    @Autowired JdbcTemplate jdbc;

    private String player() {
        return users.save(new User(UUID.randomUUID() + "@invite.test", "hash", Role.PLAYER)).getEmail();
    }

    private String bearer(String email) {
        return "Bearer " + tokens.issue(users.findByEmail(email).orElseThrow());
    }

    private League leagueRunBy(String email) {
        return invites.createOwn(email, new LeagueService.Settings("Friends", 6, null, "2099-01", 60, 3), "Founders", null);
    }

    private static int refused(Runnable action) {
        return assertThrows(LeagueException.class, action::run).getStatus().value();
    }

    @Test
    void aPlayerStartsALeagueAndRunsIt() throws Exception {
        String boss = player();
        mockMvc.perform(post("/leagues").header(HttpHeaders.AUTHORIZATION, bearer(boss)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\" Desk League \",\"leagueSize\":8,\"firstMonth\":\"2099-03\",\"seasonMonths\":4,"
                                + "\"pickSeconds\":120,\"draftAt\":\"2099-02-20T18:00:00Z\",\"teamName\":\"Boss Team\",\"teamColor\":\"#F97316\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Desk League"))
                .andExpect(jsonPath("$.seasonMonths").value(4))
                .andExpect(jsonPath("$.draftAt").value("2099-02-20T18:00:00Z"))
                .andExpect(jsonPath("$.myTeam.name").value("Boss Team"))
                .andExpect(jsonPath("$.myTeam.color").value("#f97316"))
                .andExpect(jsonPath("$.canManage").value(true))
                .andExpect(jsonPath("$.isCommissioner").value(true))
                .andExpect(jsonPath("$.commissionerTeamName").value("Boss Team"))
                .andExpect(jsonPath("$.inviteCode").isString());
    }

    @Test
    void aBadLeagueIsRefusedAndLeavesNothingBehind() throws Exception {
        String boss = player();
        long before = leagues.count();
        for (String body : List.of(
                "{\"name\":\"L\",\"leagueSize\":5,\"firstMonth\":\"2099-03\",\"teamName\":\"T\"}",
                "{\"name\":\"L\",\"leagueSize\":6,\"firstMonth\":\"2020-01\",\"teamName\":\"T\"}",
                "{\"name\":\"L\",\"leagueSize\":6,\"firstMonth\":\"2099-03\",\"teamName\":\" \"}",
                "{\"name\":\"L\",\"leagueSize\":6,\"firstMonth\":\"2099-03\",\"teamName\":\"T\",\"teamColor\":\"red;}\"}",
                "{\"name\":\"\",\"leagueSize\":6,\"firstMonth\":\"2099-03\",\"teamName\":\"T\"}")) {
            mockMvc.perform(post("/leagues").header(HttpHeaders.AUTHORIZATION, bearer(boss))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isString());
        }
        assertEquals(before, leagues.count());
    }

    @Test
    void thePreviewTellsAVisitorWhatTheyAreJoiningButNoEmails() throws Exception {
        String boss = player();
        League made = leagueRunBy(boss);
        // Typed by hand: lower case, with a dash and a space.
        String typed = made.getInviteCode().substring(0, 4).toLowerCase() + "- " + made.getInviteCode().substring(4);
        String body = mockMvc.perform(get("/invites/{code}", typed))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leagueId").value(made.getId()))
                .andExpect(jsonPath("$.name").value("Friends"))
                .andExpect(jsonPath("$.seatsLeft").value(5))
                .andExpect(jsonPath("$.commissionerTeamName").value("Founders"))
                .andExpect(jsonPath("$.teams[0].name").value("Founders"))
                .andExpect(jsonPath("$.myStatus").isEmpty())
                .andReturn().getResponse().getContentAsString();
        assertFalse(body.contains("@"), body);
        mockMvc.perform(get("/invites/" + made.getInviteCode()).header(HttpHeaders.AUTHORIZATION, bearer(boss)))
                .andExpect(jsonPath("$.myStatus").value("ACCEPTED"));
        mockMvc.perform(get("/invites/NOPENOPE")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    void onlyPlayersInTheLeagueSeeItsInviteCode() throws Exception {
        League made = leagueRunBy(player());
        String outsider = player();
        mockMvc.perform(get("/leagues/" + made.getId()).header(HttpHeaders.AUTHORIZATION, bearer(outsider)))
                .andExpect(jsonPath("$.inviteCode").isEmpty())
                .andExpect(jsonPath("$.canManage").value(false))
                .andExpect(jsonPath("$.commissionerTeamName").value("Founders"));
        String list = mockMvc.perform(get("/leagues").header(HttpHeaders.AUTHORIZATION, bearer(outsider)))
                .andReturn().getResponse().getContentAsString();
        assertFalse(list.contains(made.getInviteCode()));

        league.join(made.getId(), outsider, "Waiting Room");
        mockMvc.perform(get("/leagues/" + made.getId()).header(HttpHeaders.AUTHORIZATION, bearer(outsider)))
                .andExpect(jsonPath("$.inviteCode").isEmpty());

        invites.join(made.getInviteCode(), outsider, "Let In", null);
        mockMvc.perform(get("/leagues/" + made.getId()).header(HttpHeaders.AUTHORIZATION, bearer(outsider)))
                .andExpect(jsonPath("$.inviteCode").value(made.getInviteCode()))
                .andExpect(jsonPath("$.isCommissioner").value(false));
    }

    @Test
    void theLinkSeatsAPlayerWhoWasWaitingOrTurnedDown() {
        League made = leagueRunBy(player());
        String waiting = player();
        league.join(made.getId(), waiting, "Patient");
        invites.join(made.getInviteCode(), waiting, "Patient", "#6366f1");
        Team seated = league.teamOf(made.getId(), waiting).orElseThrow();
        assertEquals(TeamStatus.ACCEPTED, seated.getStatus());
        assertEquals("#6366f1", seated.getColor());

        String refusedOnce = player();
        league.reject(made.getId(), league.join(made.getId(), refusedOnce, "Second Try").getId());
        assertEquals(409, refused(() -> league.join(made.getId(), refusedOnce, "Asking Again")));
        invites.join(made.getInviteCode(), refusedOnce, "Second Try", null);
        assertEquals(TeamStatus.ACCEPTED, league.teamOf(made.getId(), refusedOnce).orElseThrow().getStatus());
    }

    @Test
    void aFullLeagueAndAStartedDraftTakeNobody() {
        League made = leagueRunBy(player());
        for (int i = 0; i < 5; i++) {
            invites.join(made.getInviteCode(), player(), "Team " + i, null);
        }
        LeagueException full = assertThrows(LeagueException.class,
                () -> invites.join(made.getInviteCode(), player(), "Late", null));
        assertTrue(full.getMessage().contains("full"));
        assertEquals(6, league.seatedTeams(made.getId()).stream().map(Team::getColor).distinct().count(),
                "everyone gets their own colour");

        League started = leagueRunBy(player());
        draft.startDraft(started.getId());
        LeagueException late = assertThrows(LeagueException.class,
                () -> invites.join(started.getInviteCode(), player(), "Late", null));
        assertTrue(late.getMessage().contains("draft"));
    }

    @Test
    void twoPlayersCannotBothTakeTheLastSeat() throws Exception {
        League made = leagueRunBy(player());
        for (int i = 0; i < 4; i++) {
            invites.join(made.getInviteCode(), player(), "Team " + i, null);
        }
        List<Callable<Boolean>> racers = java.util.stream.IntStream.range(0, 4).mapToObj(i -> {
            String racer = player();
            return (Callable<Boolean>) () -> {
                try {
                    invites.join(made.getInviteCode(), racer, "Racer " + i, null);
                    return true;
                } catch (LeagueException e) {
                    return false;
                }
            };
        }).toList();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            int seated = 0;
            for (var result : pool.invokeAll(racers)) {
                seated += result.get() ? 1 : 0;
            }
            assertEquals(1, seated);
        } finally {
            pool.shutdownNow();
        }
        assertEquals(6, league.acceptedCount(made.getId()));
    }

    @Test
    void teamNamesAreUniqueInALeagueAndNeverABots() {
        League made = leagueRunBy(player());
        assertEquals(409, refused(() -> invites.join(made.getInviteCode(), player(), " FOUNDERS ", null)));
        assertEquals(409, refused(() -> invites.join(made.getInviteCode(), player(), "Bull Market Bandits", null)));
        assertEquals(400, refused(() -> invites.join(made.getInviteCode(), player(), "x".repeat(41), null)));
        String second = player();
        invites.join(made.getInviteCode(), second, "Second", null);
        assertEquals(409, refused(() -> membership.updateOwnTeam(made.getId(), second, "founders", null)));
        assertEquals("SECOND", membership.updateOwnTeam(made.getId(), second, "SECOND", null).getName());
    }

    @Test
    void aNewLinkRetiresTheOldOne() {
        League made = leagueRunBy(player());
        String old = made.getInviteCode();
        String fresh = invites.regenerate(made.getId());
        assertNotEquals(old, fresh);
        assertEquals(404, refused(() -> invites.preview(old, null)));
        assertEquals(made.getId(), invites.preview(fresh, null).leagueId());
        assertTrue(league.recentAudit(made.getId()).stream()
                .anyMatch(a -> a.getAction().equals("INVITE") && !a.getDetail().contains(fresh)));
    }

    @Test
    void theCommissionerHandsOverBeforeLeaving() {
        String boss = player();
        League made = leagueRunBy(boss);
        String friend = player();
        invites.join(made.getInviteCode(), friend, "Friend", null);
        assertEquals(409, refused(() -> membership.leave(made.getId(), boss)));
        long bossTeam = league.teamOf(made.getId(), boss).orElseThrow().getId();
        assertEquals(409, refused(() -> membership.remove(made.getId(), bossTeam)));

        membership.transferCommissioner(made.getId(), league.teamOf(made.getId(), friend).orElseThrow().getId());
        assertTrue(league.league(made.getId()).isRunBy(friend));
        membership.leave(made.getId(), boss);
        assertTrue(league.teamOf(made.getId(), boss).isEmpty());
        List<String> actions = league.recentAudit(made.getId()).stream().map(LeagueAudit::getAction).toList();
        assertTrue(actions.containsAll(List.of("CREATE", "JOIN", "SETTINGS", "LEAVE")), actions.toString());
    }

    @Test
    void nobodyLeavesOrIsRemovedOnceTheDraftStarts() {
        String boss = player();
        League made = leagueRunBy(boss);
        String friend = player();
        invites.join(made.getInviteCode(), friend, "Friend", null);
        long friendTeam = league.teamOf(made.getId(), friend).orElseThrow().getId();
        draft.startDraft(made.getId());
        assertEquals(409, refused(() -> membership.leave(made.getId(), friend)));
        assertEquals(409, refused(() -> membership.remove(made.getId(), friendTeam)));
        long bot = league.seatedTeams(made.getId()).stream().filter(Team::isBot).findFirst().orElseThrow().getId();
        assertEquals(400, refused(() -> membership.transferCommissioner(made.getId(), bot)));
        // A team's look can still change during the season.
        membership.updateOwnTeam(made.getId(), friend, "Friendlier", "#10b981");
    }

    @Test
    void aRequestCanBeTakenBack() {
        League made = leagueRunBy(player());
        String hopeful = player();
        league.join(made.getId(), hopeful, "Hopeful");
        membership.leave(made.getId(), hopeful);
        assertTrue(league.teamOf(made.getId(), hopeful).isEmpty());
    }

    @Test
    void theOverviewSaysWhatEachLeagueNeeds() {
        String boss = player();
        League made = leagueRunBy(boss);
        league.join(made.getId(), player(), "Hopeful");
        LeagueOverviewService.Overview open = overviews.forPlayer(boss).get(0);
        assertEquals(1, open.pendingRequests());
        assertNull(open.rank());

        draft.startDraft(made.getId());
        LeagueOverviewService.Overview drafting = overviews.forPlayer(boss).get(0);
        assertTrue(drafting.myTurn(), "the only player is always the one the draft waits for");
        assertEquals("Founders", drafting.onTheClock());
    }

    @Test
    void leaguesFromBeforeInvitesGetACodeOnStartupOnce() {
        int id = leagues.save(new League("Old League", 6, LeagueStatus.COMPLETE)).getId();
        assertNull(leagues.findById(id).orElseThrow().getInviteCode());
        assertNull(leagues.findById(id).orElseThrow().getCommissionerEmail());

        seeder.run();
        String code = leagues.findById(id).orElseThrow().getInviteCode();
        assertTrue(code.matches("[A-HJKMNP-Z2-9]{8}"), code);

        seeder.run();
        assertEquals(code, leagues.findById(id).orElseThrow().getInviteCode());
        assertEquals(0, jdbc.queryForObject("select count(*) from leagues where invite_code is null", Integer.class));
    }
}
