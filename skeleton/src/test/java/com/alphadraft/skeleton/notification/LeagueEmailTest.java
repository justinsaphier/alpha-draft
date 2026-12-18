package com.alphadraft.skeleton.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.league.CallSheet;
import com.alphadraft.skeleton.league.CallSheetRepository;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueNotifications;
import com.alphadraft.skeleton.league.LeagueReminders;
import com.alphadraft.skeleton.league.LeagueRepository;
import com.alphadraft.skeleton.league.LeagueService;
import com.alphadraft.skeleton.league.LeagueStatus;
import com.alphadraft.skeleton.league.Notifier;
import com.alphadraft.skeleton.league.Team;
import com.alphadraft.skeleton.league.TeamRepository;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

// League emails from the event to the inbox: spaced out by kind, combined when several wait, never
// after the player turned that kind off, and reminders that go out once.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:league-email-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000",
    "app.league.reminder-check-ms=3600000",
    "app.notifications.flush-ms=3600000",
    "app.frontend-url=https://alphadraft.example"
})
@AutoConfigureMockMvc
class LeagueEmailTest {

    record Sent(String to, String subject, String body) {
    }

    static final List<Sent> OUTBOX = new ArrayList<>();
    static volatile Instant now = Instant.parse("2026-12-10T17:00:00Z");

    @TestConfiguration
    static class Fakes {

        @Bean
        @Primary
        Clock testClock() {
            return new Clock() {
                @Override
                public Instant instant() {
                    return now;
                }

                @Override
                public ZoneId getZone() {
                    return ZoneOffset.UTC;
                }

                @Override
                public Clock withZone(ZoneId zone) {
                    return this;
                }
            };
        }

        @Bean
        @Primary
        Notifier testNotifier() {
            return (to, subject, body) -> OUTBOX.add(new Sent(to, subject, body));
        }
    }

    @Autowired NotificationCenter center;
    @Autowired LeagueNotifications notifications;
    @Autowired LeagueReminders reminders;
    @Autowired LeagueService leagues;
    @Autowired LeagueRepository leagueRows;
    @Autowired TeamRepository teams;
    @Autowired CallSheetRepository sheets;
    @Autowired UserRepository users;
    @Autowired TokenService tokens;
    @Autowired TransactionTemplate transactions;
    @Autowired MockMvc mockMvc;

    @BeforeEach
    void emptyOutbox() {
        OUTBOX.clear();
    }

    private User account(String email) {
        return users.save(new User(email, "hash", Role.PLAYER));
    }

    private Team acceptedTeam(int leagueId, String email) {
        Team team = leagues.join(leagueId, email, "Team of " + email.split("@")[0]);
        return leagues.accept(leagueId, team.getId());
    }

    private int league(String name, Instant draftAt) {
        return leagues.create(new LeagueService.Settings(name, 6, draftAt, "2027-01", 90, 3)).getId();
    }

    private static void later(Duration time) {
        now = now.plus(time);
    }

    private String bearer(User user) {
        return "Bearer " + tokens.issue(user);
    }

    @Test
    void tradeNewsThatArrivesTogetherIsOneEmailAndLaterNewsWaitsAnHour() {
        account("trader@example.com");
        Team team = acceptedTeam(league("Trade League", null), "trader@example.com");

        notifications.rosterMove(team, "Trade League: trade offer from Rivals", "You get NVDA. You give MSFT.");
        notifications.rosterMove(team, "Trade League: trade offer from Others", "You get JPM. You give GS.");
        center.flush();
        assertTrue(OUTBOX.isEmpty(), "waits a moment for more news");
        later(Duration.ofMinutes(1));
        center.flush();

        assertEquals(1, OUTBOX.size());
        Sent first = OUTBOX.get(0);
        assertEquals("trader@example.com", first.to());
        assertEquals("Alpha Draft: 2 trade updates", first.subject());
        assertTrue(first.body().contains("You get NVDA.") && first.body().contains("You give GS."));
        assertTrue(first.body().contains("https://alphadraft.example/leagues/" + team.getLeagueId() + "/trades"));

        later(Duration.ofMinutes(30));
        notifications.rosterMove(team, "Trade League: your trade was vetoed", "Both rosters stay as they were.");
        later(Duration.ofMinutes(1));
        center.flush();
        assertEquals(1, OUTBOX.size(), "one trade email an hour");

        later(Duration.ofMinutes(30));
        center.flush();
        assertEquals(2, OUTBOX.size(), "offers expire, so trade news never waits a day");
        assertEquals("Trade League: your trade was vetoed", OUTBOX.get(1).subject());
    }

    @Test
    void resultsWaitForTheNextDay() {
        account("scored@example.com");
        Team team = acceptedTeam(league("Results League", null), "scored@example.com");
        notifications.monthScored("Results League", team, "January", 3, 1, 6, null);
        later(Duration.ofMinutes(1));
        center.flush();
        assertEquals(1, OUTBOX.size());

        notifications.monthScored("Results League", team, "February", 4, 1, 6, null);
        later(Duration.ofHours(23));
        center.flush();
        assertEquals(1, OUTBOX.size(), "one a day");
        later(Duration.ofHours(1));
        center.flush();
        assertEquals(2, OUTBOX.size(), "kept for the next day's email");
    }

    @Test
    void aSlowDraftEmailsEveryTurnOnceAndLeavesTheDailyLimitToFastDrafts() {
        account("slow@example.com");
        Team team = acceptedTeam(league("Slow League", null), "slow@example.com");

        notifications.yourPick("Slow League", team, "Technology", 3600, 101);
        notifications.yourPick("Slow League", team, "Technology", 3600, 101);
        assertEquals(1, OUTBOX.size(), "the same turn is told once");
        assertTrue(OUTBOX.get(0).body().contains("within 1 hour."), OUTBOX.get(0).body());
        assertFalse(OUTBOX.get(0).body().contains("one email a day"));

        later(Duration.ofMinutes(10));
        notifications.yourPick("Slow League", team, "Energy / Materials", 3600, 102);
        assertEquals(2, OUTBOX.size(), "the next turn counts too, however soon");

        notifications.yourPick("Fast League", team, "Technology", 90, 103);
        assertEquals(3, OUTBOX.size(), "a slow draft does not use up the fast draft's email");
        notifications.yourPick("Fast League", team, "Energy / Materials", 90, 104);
        assertEquals(3, OUTBOX.size());
    }

    @Test
    void aPickGoesOutAtOnceAndLaterPicksThatDayAreNotSentLate() {
        account("picker@example.com");
        Team team = acceptedTeam(league("Pick League", null), "picker@example.com");

        notifications.yourPick("Pick League", team, "Technology", 90, 1);
        assertEquals(1, OUTBOX.size());
        assertTrue(OUTBOX.get(0).body().contains("within 90 seconds"));

        later(Duration.ofMinutes(20));
        notifications.yourPick("Pick League", team, "Energy / Materials", 90, 2);
        later(Duration.ofHours(30));
        center.flush();
        assertEquals(1, OUTBOX.size(), "nobody wants to hear about a pick a day late");
    }

    @Test
    void nothingIsSentForARolledBackActionOrToAnUnknownAccount() {
        account("rollback@example.com");
        int id = league("Rollback League", null);
        Team team = acceptedTeam(id, "rollback@example.com");
        assertThrows(IllegalStateException.class, () -> transactions.executeWithoutResult(status -> {
            notifications.leagueWon("Rollback League", team, 10);
            throw new IllegalStateException("undo");
        }));
        assertTrue(OUTBOX.isEmpty());

        notifications.leagueWon("Rollback League", acceptedTeam(id, "no-account@example.com"), 10);
        assertTrue(OUTBOX.isEmpty());
    }

    @Test
    void theUnsubscribeLinkTurnsOffOnlyThatKindAndCanBeUndone() throws Exception {
        User user = account("quiet@example.com");
        Team team = acceptedTeam(league("Quiet League", null), "quiet@example.com");
        notifications.leagueWon("Quiet League", team, 12.5);
        Matcher link = Pattern.compile("https://alphadraft\\.example/unsubscribe\\?token=(\\S+)").matcher(OUTBOX.get(0).body());
        assertTrue(link.find(), "every league email can be turned off");
        String token = link.group(1);

        // As a mail app does it: no sign-in, a form body.
        mockMvc.perform(post("/auth/unsubscribe?token=" + token).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .content("List-Unsubscribe=One-Click"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.type").value("LEAGUE_WON"))
                .andExpect(jsonPath("$.enabled").value(false));

        later(Duration.ofHours(25));
        notifications.leagueWon("Quiet League", team, 12.5);
        assertEquals(1, OUTBOX.size());
        notifications.yourPick("Quiet League", team, "Technology", 90, 3);
        assertEquals(2, OUTBOX.size(), "other kinds still arrive");

        mockMvc.perform(get("/profile/notifications").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferences[?(@.type=='LEAGUE_WON')].enabled").value(false))
                .andExpect(jsonPath("$.preferences[?(@.type=='TRADES')].enabled").value(true));

        mockMvc.perform(post("/auth/resubscribe?token=" + token)).andExpect(status().isOk());
        notifications.leagueWon("Quiet League", team, 12.5);
        assertEquals(3, OUTBOX.size());

        String forged = token.replace("LEAGUE_WON", "TRADES");
        mockMvc.perform(post("/auth/unsubscribe?token=" + forged)).andExpect(status().isBadRequest());
        mockMvc.perform(post("/auth/unsubscribe")).andExpect(status().isBadRequest());
    }

    @Test
    void preferencesAreSavedPerPlayerAndUnknownKindsRefused() throws Exception {
        User user = account("prefs@example.com");
        mockMvc.perform(put("/profile/notifications").header(HttpHeaders.AUTHORIZATION, bearer(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferences\":{\"TRADES\":false,\"DRAFT\":false}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferences[?(@.type=='TRADES')].enabled").value(false));
        // Saving the same thing twice is fine, and a kind that is not named stays as it was.
        mockMvc.perform(put("/profile/notifications").header(HttpHeaders.AUTHORIZATION, bearer(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferences\":{\"TRADES\":false}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferences[?(@.type=='DRAFT')].enabled").value(false));
        mockMvc.perform(put("/profile/notifications").header(HttpHeaders.AUTHORIZATION, bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"preferences\":{\"SPAM\":true}}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").exists());
        mockMvc.perform(get("/profile/notifications")).andExpect(status().isUnauthorized());
    }

    @Test
    void aDraftReminderGoesOutOnceInTheLastHour() {
        account("drafter@example.com");
        int id = league("Reminder League", now.plus(Duration.ofHours(3)));
        acceptedTeam(id, "drafter@example.com");

        reminders.remind();
        later(Duration.ofMinutes(1));
        center.flush();
        assertTrue(OUTBOX.isEmpty(), "three hours is too early");

        later(Duration.ofMinutes(125));
        for (int i = 0; i < 3; i++) {
            reminders.remind();
            later(Duration.ofMinutes(5));
            center.flush();
        }
        assertEquals(1, OUTBOX.size());
        assertEquals("Reminder League: your draft starts soon", OUTBOX.get(0).subject());
    }

    @Test
    void onlyAPlayerWhoHasNotSentTheirCallsIsReminded() {
        account("late@example.com");
        account("ontime@example.com");
        int id = league("Calls League", null);
        Team late = acceptedTeam(id, "late@example.com");
        Team onTime = acceptedTeam(id, "ontime@example.com");
        sheets.save(new CallSheet(onTime.getId(), 0, true, "Saved"));
        League league = leagues.league(id);
        league.setStatus(LeagueStatus.PRESEASON);
        leagueRows.save(league);

        Instant before = now;
        try {
            now = Instant.parse("2026-12-31T03:00:00Z"); // 26 hours before January in New York
            reminders.remind();
            later(Duration.ofHours(3));
            reminders.remind();
            later(Duration.ofMinutes(1));
            center.flush();
        } finally {
            now = before;
        }

        assertEquals(1, OUTBOX.size());
        assertEquals("late@example.com", OUTBOX.get(0).to());
        assertTrue(OUTBOX.get(0).subject().startsWith("Calls League: your Jan 2027 calls are due"), OUTBOX.get(0).subject());
        assertTrue(OUTBOX.get(0).body().contains("/leagues/" + late.getLeagueId() + "/calls"));
        assertFalse(OUTBOX.get(0).body().contains("last month"), "there is no earlier month to carry over");
    }
}
