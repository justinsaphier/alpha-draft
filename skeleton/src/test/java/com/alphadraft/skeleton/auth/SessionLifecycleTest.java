package com.alphadraft.skeleton.auth;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.league.Notifier;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// Staying signed in, end to end through the real security chain: refreshing a token, the userId in
// every sign-in answer, and password changes and resets signing out older sessions.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:session-lifecycle-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000",
    "app.frontend-url=https://alphadraft.example"
})
@AutoConfigureMockMvc
class SessionLifecycleTest {

    private static final String PASSWORD = "first password";

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository users;
    @Autowired PasswordService passwords;
    @MockitoBean Notifier notifier;

    private static String json(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private String signUp(String email) throws Exception {
        String body = mockMvc.perform(post("/auth/signup").contentType(MediaType.APPLICATION_JSON).content(json(email, PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(users.findByEmail(email).map(User::getId).orElse(-1L)))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private ResultActions refresh(String token) throws Exception {
        return mockMvc.perform(post("/auth/refresh").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions profile(String token) throws Exception {
        return mockMvc.perform(get("/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    @Test
    void signUpSignInAndRefreshAllAnswerTokenEmailRoleAndUserId() throws Exception {
        String token = signUp("shape@example.com");
        long id = users.findByEmail("shape@example.com").orElseThrow().getId();

        mockMvc.perform(post("/auth/signin").contentType(MediaType.APPLICATION_JSON).content(json("shape@example.com", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.email").value("shape@example.com"))
                .andExpect(jsonPath("$.role").value("PLAYER"))
                .andExpect(jsonPath("$.userId").value(id));

        String body = refresh(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("shape@example.com"))
                .andExpect(jsonPath("$.role").value("PLAYER"))
                .andExpect(jsonPath("$.userId").value(id))
                .andReturn().getResponse().getContentAsString();

        String fresh = JsonPath.read(body, "$.token");
        profile(fresh).andExpect(status().isOk());
    }

    @Test
    void refreshNeedsAValidToken() throws Exception {
        String expired = new TokenService("test-secret-that-is-at-least-thirty-two-bytes-long", -1)
                .issue(new User("expired@example.com", "hash", Role.PLAYER));

        mockMvc.perform(post("/auth/refresh")).andExpect(status().isUnauthorized());
        refresh("not-a-token").andExpect(status().isUnauthorized());
        refresh(expired).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshPicksUpARoleChange() throws Exception {
        String token = signUp("promoted@example.com");
        User user = users.findByEmail("promoted@example.com").orElseThrow();
        user.promoteToAdmin();
        users.save(user);

        refresh(token).andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void aDeletedAccountCanNeitherRefreshNorUseItsToken() throws Exception {
        String token = signUp("deleted@example.com");
        users.delete(users.findByEmail("deleted@example.com").orElseThrow());

        refresh(token).andExpect(status().isUnauthorized());
        profile(token).andExpect(status().isUnauthorized());
    }

    @Test
    void changingThePasswordGivesThisSessionANewTokenAndSignsOutTheOthers() throws Exception {
        String phone = signUp("changer@example.com");
        String laptop = refresh(phone).andReturn().getResponse().getContentAsString();
        String laptopToken = JsonPath.read(laptop, "$.token");
        long id = users.findByEmail("changer@example.com").orElseThrow().getId();

        String body = mockMvc.perform(put("/profile/password").header(HttpHeaders.AUTHORIZATION, "Bearer " + phone)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"second password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("changer@example.com"))
                .andExpect(jsonPath("$.role").value("PLAYER"))
                .andExpect(jsonPath("$.userId").value(id))
                .andReturn().getResponse().getContentAsString();
        String newToken = JsonPath.read(body, "$.token");
        assertNotEquals(phone, newToken);

        // Same second or not, the session that made the change keeps working with its new token...
        profile(newToken).andExpect(status().isOk());
        refresh(newToken).andExpect(status().isOk());
        // ...and every token issued before the change is refused.
        profile(phone).andExpect(status().isUnauthorized());
        profile(laptopToken).andExpect(status().isUnauthorized());
        refresh(phone).andExpect(status().isUnauthorized());
        // Signing in with the new password works straight away.
        mockMvc.perform(post("/auth/signin").contentType(MediaType.APPLICATION_JSON)
                        .content(json("changer@example.com", "second password")))
                .andExpect(status().isOk());
    }

    @Test
    void aWrongCurrentPasswordChangesNothing() throws Exception {
        String token = signUp("careful@example.com");

        mockMvc.perform(put("/profile/password").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong password\",\"newPassword\":\"second password\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").exists());

        profile(token).andExpect(status().isOk());
    }

    @Test
    void resettingThePasswordSignsOutEverySession() throws Exception {
        String token = signUp("reset@example.com");
        passwords.requestReset("reset@example.com");
        ArgumentCaptor<String> email = ArgumentCaptor.forClass(String.class);
        verify(notifier).send(eq("reset@example.com"), anyString(), email.capture());
        Matcher link = Pattern.compile("/reset-password\\?token=([A-Za-z0-9_-]+)").matcher(email.getValue());
        assertTrue(link.find());

        mockMvc.perform(post("/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + link.group(1) + "\",\"password\":\"after the reset\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("reset@example.com"));

        profile(token).andExpect(status().isUnauthorized());
        refresh(token).andExpect(status().isUnauthorized());
        String body = mockMvc.perform(post("/auth/signin").contentType(MediaType.APPLICATION_JSON)
                        .content(json("reset@example.com", "after the reset")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        profile(JsonPath.read(body, "$.token")).andExpect(status().isOk());
    }

    // Without the dev profile, only the configured frontend origin may call the API from a browser.
    @Test
    void productionCorsAllowsOnlyTheConfiguredOrigin() throws Exception {
        mockMvc.perform(options("/leagues").header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
        mockMvc.perform(options("/leagues").header(HttpHeaders.ORIGIN, "http://localhost:5174")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
    }
}
