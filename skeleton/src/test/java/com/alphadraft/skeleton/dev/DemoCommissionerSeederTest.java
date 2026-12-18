package com.alphadraft.skeleton.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

// After a dev start, two demo leagues have a commissioner and all four have an invite code.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:demo-commissioner-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
            + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
@ActiveProfiles("dev")
class DemoCommissionerSeederTest {

    @Autowired LeagueRepository leagues;

    private League league(String name) {
        return leagues.findAll().stream().filter(l -> l.getName().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void theOpenAndDraftingLeaguesAreRunByPlayers() {
        assertEquals(DemoCast.BLAKE.email(), league(DemoDataSeeder.OPEN_LEAGUE).getCommissionerEmail());
        assertEquals(DemoCast.ALEX.email(), league(DemoDataSeeder.DRAFTING_LEAGUE).getCommissionerEmail());
        assertNull(league(DemoDataSeeder.LIVE_LEAGUE).getCommissionerEmail());
        leagues.findAll().forEach(league -> assertNotNull(league.getInviteCode(), league.getName()));
    }
}
