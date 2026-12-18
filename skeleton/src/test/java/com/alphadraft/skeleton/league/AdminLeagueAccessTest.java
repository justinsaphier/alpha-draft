package com.alphadraft.skeleton.league;

import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.config.SecurityConfig;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// Only admins may reach the league's admin endpoints; players get 403 and anonymous callers 401.
@WebMvcTest(value = AdminLeagueController.class, properties = {
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60"
})
@Import({SecurityConfig.class, TokenService.class})
class AdminLeagueAccessTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenService tokenService;

    @MockitoBean
    private LeagueService league;

    @MockitoBean
    private DraftService draft;

    @MockitoBean
    private SeasonService season;

    @MockitoBean
    private LeagueDeletionService deletion;

    @MockitoBean
    private LeagueNotifications notifications;

    private String bearer(Role role) {
        return "Bearer " + tokenService.issue(new User(role.name().toLowerCase() + "@example.com", "hash", role));
    }

    @Test
    void aPlayerIsRefusedTheAdminConsole() throws Exception {
        mockMvc.perform(get("/admin/leagues/1").header(HttpHeaders.AUTHORIZATION, bearer(Role.PLAYER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void aPlayerIsRefusedTheSeasonStart() throws Exception {
        mockMvc.perform(post("/admin/leagues/1/season/start").header(HttpHeaders.AUTHORIZATION, bearer(Role.PLAYER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void anAnonymousCallerIsAskedToSignIn() throws Exception {
        mockMvc.perform(get("/admin/leagues/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void aPlayerCannotCreateALeague() throws Exception {
        mockMvc.perform(post("/admin/leagues").header(HttpHeaders.AUTHORIZATION, bearer(Role.PLAYER))
                        .contentType("application/json").content("{\"name\":\"Mine\",\"leagueSize\":6,\"firstMonth\":\"2027-01\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void aPlayerCannotChangeTheSeasonLength() throws Exception {
        mockMvc.perform(put("/admin/leagues/1/season-length").header(HttpHeaders.AUTHORIZATION, bearer(Role.PLAYER))
                        .contentType("application/json").content("{\"months\":6}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anAdminChangesTheSeasonLength() throws Exception {
        mockMvc.perform(put("/admin/leagues/1/season-length").header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType("application/json").content("{\"months\":6}"))
                .andExpect(status().isNoContent());
        verify(league).changeSeasonLength(1, 6);
    }

    @Test
    void anAdminSetsTheFirstMonth() throws Exception {
        mockMvc.perform(put("/admin/leagues/1/first-month").header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType("application/json").content("{\"firstMonth\":\"2027-01\"}"))
                .andExpect(status().isNoContent());
        verify(league).changeFirstMonth(1, "2027-01");
    }

    @Test
    void anAdminReachesTheDraftStart() throws Exception {
        mockMvc.perform(post("/admin/leagues/1/draft/start").header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN)))
                .andExpect(status().isNoContent());
    }
}
