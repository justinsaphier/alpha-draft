package com.alphadraft.skeleton.controller;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.config.SecurityConfig;
import com.alphadraft.skeleton.price.PriceRefreshService;
import com.alphadraft.skeleton.price.PriceRefreshService.StartOutcome;
import com.alphadraft.skeleton.price.PriceRefreshStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(value = ScheduledPriceController.class, properties = {
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.prices.cron-token=s3cret-cron-token"
})
@Import({SecurityConfig.class, TokenService.class})
class ScheduledPriceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PriceRefreshService refresh;

    private static PriceRefreshStatus running() {
        return new PriceRefreshStatus(true, true, null, null, null, null);
    }

    @Test
    void theRightTokenStartsARefreshWithoutASignIn() throws Exception {
        when(refresh.start()).thenReturn(StartOutcome.STARTED);
        when(refresh.status()).thenReturn(running());

        mockMvc.perform(post("/prices/scheduled").header("X-Cron-Token", "s3cret-cron-token"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.running").value(true));
    }

    @Test
    void aRunAlreadyInProgressIsAConflict() throws Exception {
        when(refresh.start()).thenReturn(StartOutcome.ALREADY_RUNNING);
        when(refresh.status()).thenReturn(running());

        mockMvc.perform(post("/prices/scheduled").header("X-Cron-Token", "s3cret-cron-token"))
                .andExpect(status().isConflict());
    }

    @Test
    void noApiKeyIsServiceUnavailable() throws Exception {
        when(refresh.start()).thenReturn(StartOutcome.NOT_CONFIGURED);
        when(refresh.status()).thenReturn(new PriceRefreshStatus(false, false, null, null, null, null));

        mockMvc.perform(post("/prices/scheduled").header("X-Cron-Token", "s3cret-cron-token"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void aMissingOrWrongTokenIsRejectedAndStartsNothing() throws Exception {
        mockMvc.perform(post("/prices/scheduled")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/prices/scheduled").header("X-Cron-Token", "guess"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/prices/scheduled").header("X-Cron-Token", "guess"))
                .andExpect(status().isUnauthorized());

        verify(refresh, never()).start();
    }

    @Test
    void statusIsReportedForPolling() throws Exception {
        when(refresh.status()).thenReturn(new PriceRefreshStatus(true, false, null, null, 498, null));

        mockMvc.perform(get("/prices/scheduled").header("X-Cron-Token", "s3cret-cron-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(false))
                .andExpect(jsonPath("$.lastStored").value(498));
    }
}
