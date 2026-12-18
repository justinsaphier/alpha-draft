package com.alphadraft.skeleton.league;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

// On every start, stores the rosters of leagues that finished their draft before rosters had a table
// of their own. Leagues that already have them are left alone. Runs last, after LeagueSeeder has
// given old rows their league. If it fails, rosters are still read from the draft board.
@Component
@Order
public class RosterBackfill implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(RosterBackfill.class);

    private final LeagueService leagues;
    private final RosterService rosters;

    public RosterBackfill(LeagueService leagues, RosterService rosters) {
        this.leagues = leagues;
        this.rosters = rosters;
    }

    @Override
    public void run(String... args) {
        for (League league : leagues.all()) {
            try {
                if (rosters.storeDraftedRosters(league.getId())) {
                    log.info("{}: stored the drafted rosters", league.getName());
                }
            } catch (RuntimeException e) {
                log.warn("{}: could not store the drafted rosters: {}", league.getName(), e.getMessage());
            }
        }
    }
}
