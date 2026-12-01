package com.alphadraft.skeleton.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.config.SecurityConfig;
import com.alphadraft.skeleton.league.LeagueRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// /health needs no sign-in and reports whether the database answers.
@WebMvcTest(value = HealthController.class, properties = {
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60"
})
@Import({SecurityConfig.class, TokenService.class})
class HealthControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean LeagueRepository leagues;

    @Test
    void anyoneCanCheckHealth() throws Exception {
        when(leagues.count()).thenReturn(2L);
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.leagues").value(2));
    }

    @Test
    void aDatabaseOutageIsReportedAs503() throws Exception {
        when(leagues.count()).thenThrow(new DataAccessResourceFailureException("down"));
        mockMvc.perform(get("/health")).andExpect(status().isServiceUnavailable());
    }
}
