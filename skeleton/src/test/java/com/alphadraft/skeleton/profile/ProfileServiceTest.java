package com.alphadraft.skeleton.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.league.LeagueService;
import com.alphadraft.skeleton.league.Trophy;
import com.alphadraft.skeleton.league.TrophyRepository;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

// Profiles: name, bio and credentials the player writes, what other players can see, and the trophy table.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:profile-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
class ProfileServiceTest {

    @Autowired ProfileService profiles;
    @Autowired UserRepository users;
    @Autowired TrophyRepository trophies;
    @Autowired LeagueService league;

    private User account(String email) {
        return users.save(new User(email, "hash", Role.PLAYER));
    }

    @Test
    void aPlayerWritesTheirProfileAndBlankFieldsAreCleared() {
        account("writer@example.com");
        var saved = profiles.update("writer@example.com", "  Warren  ", "Long-term value investor.",
                "CFA charterholder; 10 years in equity research");
        assertEquals("Warren", saved.displayName());
        assertEquals("Warren", saved.publicName());
        assertEquals("Long-term value investor.", saved.bio());
        assertEquals("CFA charterholder; 10 years in equity research", saved.credentials());

        var cleared = profiles.update("writer@example.com", " ", "", null);
        assertNull(cleared.displayName());
        assertNull(cleared.bio());
        assertEquals("Player " + cleared.id(), cleared.publicName(), "no name falls back to the player number");
    }

    @Test
    void tooLongFieldsAreRefused() {
        account("long@example.com");
        assertThrows(ProfileException.class, () -> profiles.update("long@example.com", "x".repeat(41), null, null));
        assertThrows(ProfileException.class, () -> profiles.update("long@example.com", null, "x".repeat(1001), null));
        assertThrows(ProfileException.class, () -> profiles.update("long@example.com", null, null, "x".repeat(301)));
    }

    @Test
    void otherPlayersSeeTheProfileButNotTheEmailOrPendingRequests() {
        User user = account("private@example.com");
        profiles.update("private@example.com", "Quiet Investor", "Bio", "Series 7");
        int id = league.create(new LeagueService.Settings("Pending League", 6, null, "2026-12", 30, null)).getId();
        league.join(id, "private@example.com", "Waiting Team");

        var own = profiles.own("private@example.com");
        assertEquals("private@example.com", own.email());
        assertEquals(1, own.leagues().size(), "the player sees their own pending request");
        assertNull(own.leagues().get(0).rank());
        assertEquals(0, own.career().leaguesPlayed(), "a pending request is not a league played");
        assertNull(own.career().bestFinish());

        var seen = profiles.publicProfile(user.getId());
        assertNull(seen.email());
        assertEquals("Quiet Investor", seen.publicName());
        assertEquals("Series 7", seen.credentials());
        assertTrue(seen.leagues().isEmpty(), "others only see leagues the player plays in");
    }

    @Test
    void anUnknownPlayerIsNotFound() {
        ProfileException e = assertThrows(ProfileException.class, () -> profiles.publicProfile(999_999));
        assertEquals(404, e.getStatus().value());
    }

    @Test
    void theTrophyTableRanksPlayersByLeaguesWon() {
        User ace = account("ace@example.com");
        User runner = account("runner@example.com");
        User other = account("other@example.com");
        profiles.update("ace@example.com", "Ace", null, null);
        profiles.update("runner@example.com", "Runner", null, null);
        profiles.update("other@example.com", "Other", null, null);
        Instant now = Instant.now();
        trophies.save(new Trophy(9001, "League A", "Ace Team", "ace@example.com", 50, 3, now));
        trophies.save(new Trophy(9002, "League B", "Ace Team", "ace@example.com", 40, 3, now));
        trophies.save(new Trophy(9003, "League C", "Runner Team", "runner@example.com", 30, 3, now));
        trophies.save(new Trophy(9004, "League D", "Other Team", "other@example.com", 20, 3, now));

        List<ProfileService.TrophyTableRow> table = profiles.trophyTable().stream()
                .filter(r -> List.of(ace.getId(), runner.getId(), other.getId()).contains(r.userId())).toList();
        assertEquals("Ace", table.get(0).name());
        assertEquals(2, table.get(0).wins());
        assertEquals(1, table.get(0).rank());
        assertEquals(2, table.get(0).trophies().size());
        assertNull(table.get(0).trophies().get(0).teamId(), "a trophy outlives its league");
        assertEquals(table.get(1).rank(), table.get(2).rank(), "one win each shares a rank");

        assertEquals(2, profiles.publicProfile(ace.getId()).trophyCount());
        assertEquals("League A", profiles.publicProfile(ace.getId()).trophies().stream()
                .filter(t -> t.leagueId() == 9001).findFirst().orElseThrow().leagueName());
    }
}
