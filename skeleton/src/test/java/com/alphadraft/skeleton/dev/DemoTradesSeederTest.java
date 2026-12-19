package com.alphadraft.skeleton.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueService;
import com.alphadraft.skeleton.league.MoveViews;
import com.alphadraft.skeleton.league.Team;
import com.alphadraft.skeleton.league.TradeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

// The dev data has something to look at on every trade screen.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:demo-trades-seeder-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
            + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000",
    "app.league.moves-check-ms=3600000"
})
@ActiveProfiles("dev")
class DemoTradesSeederTest {

    @Autowired DemoTradesSeeder seeder;
    @Autowired LeagueService leagues;
    @Autowired MoveViews views;
    @Autowired TradeRepository trades;
    @Autowired DevClock clock;

    @Test
    void theLiveLeagueHasAnOfferATradeAndAStockOnWaivers() {
        League live = leagues.all().stream().filter(l -> l.getName().equals(DemoDataSeeder.LIVE_LEAGUE)).findFirst().orElseThrow();
        Team alex = leagues.teamOf(live.getId(), DemoCast.ALEX.email()).orElseThrow();
        MoveViews.Center center = views.center(live.getId(), alex, false);
        assertEquals(DemoCast.BLAKE.teamName(), center.incoming().get(0).from().name());
        assertEquals(1, center.incoming().size());
        assertEquals(1, center.outgoing().size());
        assertEquals(1, center.league().size());
        assertTrue(center.incoming().get(0).swaps().get(0).give().return3m() != null);
        assertEquals(1, views.freeAgents(live.getId(), 4, alex).stocks().stream().filter(s -> s.waiversUntil() != null).count());
        assertEquals(2, views.log(live.getId(), alex, false, 0, 25).total());
        assertFalse(clock.isReplaying());

        long before = trades.count();
        seeder.onReady();
        assertEquals(before, trades.count());
    }
}
