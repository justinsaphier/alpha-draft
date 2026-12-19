package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// Who may call each endpoint this area added: a signed-out visitor, a player outside the league, a
// player in it, its commissioner, and the site admin.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:league-access-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
@AutoConfigureMockMvc
class LeagueAccessTest {

    private static final String SETTINGS = "{\"name\":\"Renamed\",\"leagueSize\":8,\"firstMonth\":\"2099-01\",\"pickSeconds\":60}";

    @Autowired MockMvc mockMvc;
    @Autowired TokenService tokens;
    @Autowired UserRepository users;
    @Autowired InviteService invites;
    @Autowired LeagueService league;
    @MockitoBean LeagueNotifications notifications;

    private User outsider;
    private User member;
    private User commissioner;
    private User admin;
    private int leagueId;
    private String code;
    private long memberTeam;
    private long pendingTeam;

    @BeforeEach
    void aLeagueWithAMemberAndARequest() {
        outsider = user(Role.PLAYER);
        member = user(Role.PLAYER);
        commissioner = user(Role.PLAYER);
        admin = user(Role.ADMIN);
        League created = invites.createOwn(commissioner.getEmail(),
                new LeagueService.Settings("Access League", 6, null, "2099-01", 60, 3), "Bosses", null);
        leagueId = created.getId();
        code = created.getInviteCode();
        invites.join(code, member.getEmail(), "Members", null);
        memberTeam = league.teamOf(leagueId, member.getEmail()).orElseThrow().getId();
        pendingTeam = league.join(leagueId, user(Role.PLAYER).getEmail(), "Hopefuls").getId();
    }

    private User user(Role role) {
        return users.save(new User(UUID.randomUUID() + "@league.test", "hash", role));
    }

    private int status(MockHttpServletRequestBuilder request, User caller) throws Exception {
        if (caller != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.issue(caller));
        }
        return mockMvc.perform(request).andReturn().getResponse().getStatus();
    }

    // One manager action: its name, the request, and the status a manager gets on this fresh league. A
    // 409 is the league's own rule (no season to finalize yet), so the caller got past the access check.
    private record Action(String name, Function<LeagueAccessTest, MockHttpServletRequestBuilder> request, int allowed) {
        @Override
        public String toString() {
            return name;
        }
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    static List<Action> managerActions() {
        return List.of(
                new Action("view", t -> get(t.manage("")), 200),
                new Action("settings", t -> json(put(t.manage("/settings")), SETTINGS), 204),
                new Action("season length", t -> json(put(t.manage("/season-length")), "{\"months\":6}"), 204),
                new Action("first month", t -> json(put(t.manage("/first-month")), "{\"firstMonth\":\"2099-02\"}"), 204),
                new Action("accept", t -> post(t.manage("/teams/" + t.pendingTeam + "/accept")), 204),
                new Action("reject", t -> post(t.manage("/teams/" + t.pendingTeam + "/reject")), 204),
                new Action("remove", t -> delete(t.manage("/teams/" + t.memberTeam)), 204),
                new Action("new invite", t -> post(t.manage("/invite")), 200),
                new Action("transfer", t -> json(post(t.manage("/commissioner")), "{\"teamId\":" + t.memberTeam + "}"), 204),
                new Action("start draft", t -> post(t.manage("/draft/start")), 204),
                new Action("start season", t -> post(t.manage("/season/start")), 409),
                new Action("finalize", t -> post(t.manage("/months/finalize")), 409),
                new Action("set price", t -> json(put(t.manage("/snapshots/AAPL/0")), "{\"close\":10}"), 409),
                new Action("clear price", t -> delete(t.manage("/snapshots/AAPL/0")), 400),
                new Action("delete", t -> json(post(t.manage("/delete")), "{\"confirmName\":\"Access League\"}"), 204));
    }

    private String manage(String rest) {
        return "/leagues/" + leagueId + "/manage" + rest;
    }

    @ParameterizedTest
    @MethodSource("managerActions")
    void onlyTheCommissionerAndTheSiteAdminManageALeague(Action action) throws Exception {
        assertEquals(401, status(action.request().apply(this), null), "signed out");
        assertEquals(403, status(action.request().apply(this), outsider), "not in the league");
        assertEquals(403, status(action.request().apply(this), member), "a member");
        assertEquals(action.allowed(), status(action.request().apply(this), commissioner), "the commissioner");
        aLeagueWithAMemberAndARequest();
        assertEquals(action.allowed(), status(action.request().apply(this), admin), "the site admin");
    }

    @Test
    void aCommissionerHasNoPowerOverAnotherLeague() throws Exception {
        String other = "/leagues/" + league.create(new LeagueService.Settings("Other", 6, null, "2099-01", 60, 3)).getId();
        assertEquals(403, status(post(other + "/manage/draft/start"), commissioner));
        assertEquals(403, status(get("/admin/leagues/" + leagueId), commissioner), "the site admin's endpoints stay theirs");
        assertEquals(200, status(get("/admin/leagues/" + leagueId), admin));
        assertEquals(404, status(get("/leagues/987654/manage"), admin));
    }

    @Test
    void anotherLeaguesTeamCannotBeTouched() throws Exception {
        int other = invites.createOwn(outsider.getEmail(),
                new LeagueService.Settings("Elsewhere", 6, null, "2099-01", 60, 3), "Others", null).getId();
        long theirs = league.teamOf(other, outsider.getEmail()).orElseThrow().getId();
        assertEquals(404, status(delete(manage("/teams/" + theirs)), commissioner));
        assertEquals(404, status(json(post(manage("/commissioner")), "{\"teamId\":" + theirs + "}"), commissioner));
    }

    @Test
    void creatingAndJoiningNeedASignInButThePreviewDoesNot() throws Exception {
        String league = "{\"name\":\"Mine\",\"leagueSize\":6,\"firstMonth\":\"2099-01\",\"teamName\":\"Me\"}";
        assertEquals(401, status(json(post("/leagues"), league), null));
        assertEquals(201, status(json(post("/leagues"), league), outsider));
        assertEquals(201, status(json(post("/leagues"), league), admin));

        assertEquals(200, status(get("/invites/" + code), null));
        assertEquals(200, status(get("/invites/" + code), outsider));
        assertEquals(401, status(json(post("/invites/" + code + "/join"), "{\"teamName\":\"New\"}"), null));
        assertEquals(201, status(json(post("/invites/" + code + "/join"), "{\"teamName\":\"New\"}"), outsider));
        assertEquals(409, status(json(post("/invites/" + code + "/join"), "{\"teamName\":\"Again\"}"), member));
        assertEquals(409, status(json(post("/invites/" + code + "/join"), "{\"teamName\":\"Again\"}"), commissioner));
    }

    @Test
    void onlyAPlayerInTheLeagueChangesATeamOrLeaves() throws Exception {
        String team = "/leagues/" + leagueId + "/my-team";
        assertEquals(401, status(json(put(team), "{\"name\":\"X\"}"), null));
        assertEquals(403, status(json(put(team), "{\"name\":\"X\"}"), outsider));
        assertEquals(403, status(json(put(team), "{\"name\":\"X\"}"), admin), "the site admin has no team here");
        assertEquals(200, status(json(put(team), "{\"name\":\"X\"}"), member));
        assertEquals(200, status(json(put(team), "{\"name\":\"Y\"}"), commissioner));

        String leave = "/leagues/" + leagueId + "/leave";
        assertEquals(401, status(post(leave), null));
        assertEquals(403, status(post(leave), outsider));
        assertEquals(409, status(post(leave), commissioner));
        assertEquals(204, status(post(leave), member));
    }

    @Test
    void theOverviewIsForSignedInPlayersAndTheStatsForTheAdmin() throws Exception {
        assertEquals(401, status(get("/leagues/overview"), null));
        assertEquals(200, status(get("/leagues/overview"), outsider));
        assertEquals(200, status(get("/leagues/overview"), member));
        assertEquals(401, status(get("/admin/stats"), null));
        assertEquals(403, status(get("/admin/stats"), commissioner));
        assertEquals(200, status(get("/admin/stats"), admin));
    }

    @Test
    void askingToJoinTellsTheCommissioner() throws Exception {
        assertEquals(201, status(json(post("/leagues/" + leagueId + "/join"), "{\"teamName\":\"Askers\"}"), outsider));

        verify(notifications).joinRequested(argThat(asked -> asked.isRunBy(commissioner.getEmail())),
                argThat(team -> team.getName().equals("Askers")));
    }

    @Test
    void acceptingARequestTellsThePlayer() throws Exception {
        assertEquals(204, status(post(manage("/teams/" + pendingTeam + "/accept")), commissioner));

        verify(notifications).joinAccepted(eq("Access League"), argThat(team -> team.getId() == pendingTeam));
    }
}
