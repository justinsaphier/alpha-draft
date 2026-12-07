package com.alphadraft.skeleton.controller;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.config.SecurityConfig;
import com.alphadraft.skeleton.price.PriceRefreshService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// With no PRICE_CRON_TOKEN set, the scheduled endpoint is switched off, even for an empty header.
@WebMvcTest(value = ScheduledPriceController.class, properties = {
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.prices.cron-token="
})
@Import({SecurityConfig.class, TokenService.class})
class ScheduledPriceControllerDisabledTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PriceRefreshService refresh;

    @Test
    void withoutATokenConfiguredTheEndpointIsOff() throws Exception {
        mockMvc.perform(post("/prices/scheduled").header("X-Cron-Token", "")).andExpect(status().isNotFound());
        mockMvc.perform(post("/prices/scheduled")).andExpect(status().isNotFound());

        verify(refresh, never()).start();
    }
}
