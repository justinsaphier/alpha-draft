package com.alphadraft.skeleton.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.PasswordService;
import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.league.EmailNotifier;
import com.alphadraft.skeleton.league.Notifier;
import com.alphadraft.skeleton.mail.EmailSender;
import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.notification.NotificationCenter;
import com.alphadraft.skeleton.price.ClosingPriceProvider;
import com.alphadraft.skeleton.price.EndOfDayPriceJob;
import com.alphadraft.skeleton.price.TwelveDataClosingPriceProvider;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import java.sql.Connection;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

// The dev profile with a developer's usual skeleton/.env values present must still run only on its own
// H2 file, with simulated prices, logged email and its own admin and signing key. The env-style keys
// below stand in for a real .env: application.properties reads them, and the dev profile must override
// every setting that uses them.
@SpringBootTest(properties = {
    "SUPABASE_DB_URL=jdbc:postgresql://db.example.supabase.co:5432/postgres",
    "SUPABASE_DB_USERNAME=postgres",
    "SUPABASE_DB_PASSWORD=not-a-real-password",
    "JWT_SECRET=production-secret-that-is-at-least-thirty-two-bytes",
    "ADMIN_EMAIL=owner@example.com",
    "ADMIN_PASSWORD=owner-password",
    "TWELVE_DATA_API_KEY=not-a-real-key",
    "MAIL_HOST=smtp.example.com",
    "MAIL_USERNAME=mailer@example.com",
    "MAIL_PASSWORD=not-a-real-password",
    "MAIL_PROVIDER=brevo",
    "MAIL_FROM=owner@example.com",
    "BREVO_API_KEY=not-a-real-key",
    "PRICE_CRON_TOKEN=not-a-real-token",
    "app.dev.data-dir=./target/dev-profile-safety-test",
    "app.dev.reset=true",
    "app.dev.seed=false",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
@ActiveProfiles("dev")
@AutoConfigureMockMvc
class DevProfileSafetyTest {

    @Autowired ApplicationContext context;
    @Autowired Environment environment;
    @Autowired DataSource dataSource;
    @Autowired UserRepository users;
    @Autowired TokenService tokens;
    @Autowired EndOfDayPriceJob priceJob;
    @Autowired DailyPriceRepository prices;
    @Autowired MockMvc mockMvc;

    @Test
    void theDatabaseIsTheLocalH2FileNeverSupabase() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertEquals("H2", connection.getMetaData().getDatabaseProductName());
            String url = connection.getMetaData().getURL();
            assertTrue(url.startsWith("jdbc:h2:file:./target/dev-profile-safety-test/"), url);
        }
        assertEquals("create", environment.getProperty("spring.jpa.hibernate.ddl-auto"));
    }

    @Test
    void pricesAreSimulatedAndTheRefreshWorksOffline() {
        assertInstanceOf(FakeClosingPriceProvider.class, context.getBean(ClosingPriceProvider.class));
        assertTrue(context.getBeansOfType(TwelveDataClosingPriceProvider.class).isEmpty());

        int stored = priceJob.recordClosingPrices();

        assertTrue(stored > 400, "stored " + stored);
        List<DailyPrice> latest = prices.findLatestForEachStock();
        assertTrue(latest.stream().allMatch(p -> FakeClosingPriceProvider.SOURCE.equals(p.getSource())));
    }

    @Test
    void emailIsOnlyEverLogged() {
        assertInstanceOf(DevLogNotifier.class, context.getBean(Notifier.class));
        assertTrue(context.getBeansOfType(EmailNotifier.class).isEmpty());
        assertTrue(context.getBeansOfType(EmailSender.class).isEmpty());
        assertInstanceOf(DevLogNotifier.class,
                ReflectionTestUtils.getField(context.getBean(PasswordService.class), "notifier"));
        assertInstanceOf(DevLogNotifier.class,
                ReflectionTestUtils.getField(context.getBean(NotificationCenter.class), "notifier"));
    }

    @Test
    void theAdminAndSigningKeyAreTheDevOnes() {
        User admin = users.findByEmail("admin@alphadraft.test").orElseThrow();
        assertEquals(Role.ADMIN, admin.getRole());
        assertTrue(users.findByEmail("owner@example.com").isEmpty());

        User player = new User("someone@alphadraft.test", "hash", Role.PLAYER);
        String devToken = new TokenService("dev-only-secret-that-is-never-used-in-production", 60).issue(player);
        String productionToken = new TokenService("production-secret-that-is-at-least-thirty-two-bytes", 60).issue(player);
        assertEquals("someone@alphadraft.test", tokens.parse(devToken).getSubject());
        assertThrows(JwtException.class, () -> tokens.parse(productionToken));
    }

    @Test
    void theFrontendMayRunOnAnyLocalPortAndTheCronEndpointIsOff() throws Exception {
        mockMvc.perform(options("/leagues").header(HttpHeaders.ORIGIN, "http://localhost:5174")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5174"));
        mockMvc.perform(options("/leagues").header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/prices/scheduled").header("X-Cron-Token", "not-a-real-token"))
                .andExpect(status().isNotFound());
    }
}
