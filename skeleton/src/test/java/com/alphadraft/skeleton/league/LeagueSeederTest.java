package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

// On start, rows saved before there could be several leagues (no league id) move into the oldest league.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:league-seeder-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
class LeagueSeederTest {

    @Autowired LeagueSeeder seeder;
    @Autowired LeagueRepository leagues;
    @Autowired TeamRepository teams;
    @Autowired JdbcTemplate jdbc;

    @Test
    void aFirstLeagueExistsAfterStartup() {
        assertFalse(leagues.findAll().isEmpty());
    }

    @Test
    void aLeagueThatHasNotStartedGetsAFirstMonthIfItHasNone() {
        int id = leagues.save(new League("No Month", 6, LeagueStatus.PRESEASON)).getId();

        seeder.run();

        String first = leagues.findById(id).orElseThrow().getFirstMonth();
        assertEquals(java.time.YearMonth.now(java.time.ZoneOffset.UTC).plusMonths(1).toString(), first);
    }

    @Test
    void rowsWithoutALeagueMoveIntoTheOldestLeague() {
        jdbc.update("insert into league_teams (name, color, owner_email, status, bot, requested_at) "
                + "values ('Old Team', '#000000', 'old@league.test', 'ACCEPTED', false, current_timestamp)");
        jdbc.update("insert into league_audit (at, action, detail) values (current_timestamp, 'JOIN', 'old row')");

        seeder.run();

        int oldest = leagues.findAllByOrderByIdAsc().get(0).getId();
        assertEquals("Old Team", teams.findByLeagueIdAndOwnerEmailIgnoreCase(oldest, "old@league.test").orElseThrow().getName());
        assertEquals(0, jdbc.queryForObject("select count(*) from league_teams where league_id is null", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from league_audit where league_id is null", Integer.class));
    }
}
