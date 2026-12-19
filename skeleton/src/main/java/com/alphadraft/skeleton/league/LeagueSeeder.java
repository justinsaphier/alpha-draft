package com.alphadraft.skeleton.league;

import jakarta.persistence.EntityManager;
import java.sql.Connection;
import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

// Runs on every start:
//  1. Creates a first league when there are none, so a new install has somewhere to play.
//  2. Moves rows saved before there could be several leagues (league id still empty) into the
//     oldest league.
//  3. Gives a league that has not started its season, and has no first month (possible on leagues
//     created before the first month was required), next month as its first month. The admin can
//     change it until the season starts.
//  4. Gives every league without an invite code one, so leagues from before invite links have a link.
//  5. On PostgreSQL, drops the old unique rules that allowed only one team per email and one price
//     per stock and month across the whole app. Hibernate's schema update adds the new per-league
//     rules but never removes old ones.
@Component
public class LeagueSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(LeagueSeeder.class);

    // Tables whose unique rules must now include league_id.
    private static final List<String> PER_LEAGUE_TABLES = List.of("league_teams", "league_price_snapshots");

    private final LeagueRepository leagues;
    private final EntityManager entities;
    private final TransactionTemplate transactions;
    private final JdbcTemplate jdbc;
    private final DataSource dataSource;
    private final Clock clock;
    private final InviteCodes inviteCodes;

    public LeagueSeeder(LeagueRepository leagues, EntityManager entities, TransactionTemplate transactions,
                        JdbcTemplate jdbc, DataSource dataSource, Clock clock,
                        InviteCodes inviteCodes) {
        this.inviteCodes = inviteCodes;
        this.clock = clock;
        this.leagues = leagues;
        this.entities = entities;
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.dataSource = dataSource;
    }

    @Override
    public void run(String... args) {
        if (leagues.count() == 0) {
            leagues.save(new League(League.DEFAULT_NAME, League.DEFAULT_SIZE, LeagueStatus.REGISTRATION));
        }
        int oldest = leagues.findAllByOrderByIdAsc().get(0).getId();
        transactions.executeWithoutResult(status -> {
            int moved = 0;
            for (String entity : List.of("Team", "DraftPick", "PriceSnapshot", "LeagueAudit")) {
                moved += entities.createQuery("update " + entity + " e set e.leagueId = :id where e.leagueId is null")
                        .setParameter("id", oldest)
                        .executeUpdate();
            }
            if (moved > 0) {
                log.info("Moved {} rows from before multiple leagues into league {}", moved, oldest);
            }
        });
        String nextMonth = YearMonth.now(clock).plusMonths(1).toString();
        for (League league : leagues.findAll()) {
            boolean started = league.getStatus() == LeagueStatus.IN_SEASON || league.getStatus() == LeagueStatus.COMPLETE;
            if (league.getFirstMonth() == null && !started) {
                league.setFirstMonth(nextMonth);
                leagues.save(league);
                log.info("League {} had no first month; set it to {}", league.getId(), nextMonth);
            }
        }
        int coded = inviteCodes.backfill();
        if (coded > 0) {
            log.info("Gave {} leagues an invite code", coded);
        }
        if (isPostgres()) {
            PER_LEAGUE_TABLES.forEach(this::dropUniqueRulesWithoutLeague);
        }
    }

    private boolean isPostgres() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.getMetaData().getDatabaseProductName().toLowerCase().contains("postgres");
        } catch (Exception e) {
            return false;
        }
    }

    private void dropUniqueRulesWithoutLeague(String table) {
        try {
            List<String> names = jdbc.queryForList("""
                    select c.conname from pg_constraint c
                    where c.contype = 'u' and c.conrelid = to_regclass(?)
                      and not exists (select 1 from pg_attribute a
                                      where a.attrelid = c.conrelid and a.attnum = any(c.conkey)
                                        and a.attname = 'league_id')
                    """, String.class, table);
            for (String name : names) {
                jdbc.execute("alter table " + table + " drop constraint \"" + name.replace("\"", "") + "\"");
                log.info("Dropped the old unique rule {} on {}", name, table);
            }
        } catch (RuntimeException e) {
            log.warn("Could not check the unique rules on {}: {}", table, e.getMessage());
        }
    }
}
