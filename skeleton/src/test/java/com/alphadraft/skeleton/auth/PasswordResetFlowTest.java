package com.alphadraft.skeleton.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.mail.FakeMailServer;
import com.jayway.jsonpath.JsonPath;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// A forgotten password from start to finish as production runs it: the real endpoints, the real Brevo
// sender, and a mail server on this machine in place of Brevo.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:reset-flow-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000",
    "app.frontend-url=https://alphadraft.example",
    "app.mail.provider=brevo",
    "app.mail.from=owner@example.com",
    "app.mail.brevo.api-key=test-key"
})
@AutoConfigureMockMvc
class PasswordResetFlowTest {

    private static final FakeMailServer MAIL = new FakeMailServer();

    @DynamicPropertySource
    static void mailServer(DynamicPropertyRegistry registry) {
        registry.add("app.mail.brevo.url", MAIL::url);
    }

    @AfterAll
    static void stop() {
        MAIL.close();
    }

    @Autowired MockMvc mockMvc;

    private ResultActions send(String path, String json) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String credentials(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private ResultActions forgot(String email) throws Exception {
        return send("/auth/forgot-password", "{\"email\":\"" + email + "\"}");
    }

    private String tokenIn(FakeMailServer.Request email) {
        Matcher link = Pattern.compile("https://alphadraft\\.example/reset-password\\?token=([A-Za-z0-9_-]+)")
                .matcher((String) JsonPath.read(email.body(), "$.textContent"));
        assertTrue(link.find());
        return link.group(1);
    }

    @Test
    void requestEmailLinkResetAndSignIn() throws Exception {
        String oldSession = JsonPath.read(send("/auth/signup", credentials("walk@example.com", "first password"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.token");

        forgot(" Walk@Example.com ").andExpect(status().isAccepted());

        FakeMailServer.Request email = MAIL.next(10);
        assertNotNull(email, "the reset email reached the provider");
        assertEquals("walk@example.com", JsonPath.read(email.body(), "$.to[0].email"));
        String token = tokenIn(email);
        assertTrue(((String) JsonPath.read(email.body(), "$.htmlContent")).contains("reset-password?token=" + token));

        send("/auth/reset-password/check", "{\"token\":\"" + token + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("walk@example.com"));

        String reset = "{\"token\":\"" + token + "\",\"password\":\"second password\"}";
        String session = JsonPath.read(send("/auth/reset-password", reset).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("walk@example.com"))
                .andReturn().getResponse().getContentAsString(), "$.token");

        mockMvc.perform(get("/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + session)).andExpect(status().isOk());
        mockMvc.perform(get("/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldSession))
                .andExpect(status().isUnauthorized());
        send("/auth/signin", credentials("walk@example.com", "second password")).andExpect(status().isOk());
        send("/auth/signin", credentials("walk@example.com", "first password")).andExpect(status().isUnauthorized());

        // The link has done its job.
        send("/auth/reset-password", reset).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").exists());
        send("/auth/reset-password/check", "{\"token\":\"" + token + "\"}").andExpect(status().isBadRequest());
    }

    @Test
    void anUnknownEmailAndAnOverusedOneGetTheSameAnswer() throws Exception {
        send("/auth/signup", credentials("often@example.com", "first password")).andExpect(status().isCreated());
        String known = forgot("often@example.com").andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        String firstToken = tokenIn(MAIL.next(10));
        for (int i = 0; i < 3; i++) {
            assertEquals(known, forgot("often@example.com").andExpect(status().isAccepted())
                    .andReturn().getResponse().getContentAsString());
        }
        assertNotNull(MAIL.next(10));
        assertNotNull(MAIL.next(10));
        assertEquals(known, forgot("stranger@example.com").andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString());
        assertNull(MAIL.next(1), "three emails an hour at most, and none to a stranger");

        // Asking again did not break the first link.
        send("/auth/reset-password/check", "{\"token\":\"" + firstToken + "\"}").andExpect(status().isOk());
    }
}
