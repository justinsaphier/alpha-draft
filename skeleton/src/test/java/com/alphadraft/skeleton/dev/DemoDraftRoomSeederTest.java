package com.alphadraft.skeleton.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.league.DraftPick;
import com.alphadraft.skeleton.league.DraftQueueService;
import com.alphadraft.skeleton.league.DraftService;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

// In the dev demo, Alex can play Draft Night alone: there is a queue to draft from, and the turn comes
// straight back after every pick.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:demo-draft-room-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
            + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000"
})
@ActiveProfiles("dev")
class DemoDraftRoomSeederTest {

    @Autowired LeagueService leagues;
    @Autowired DraftService draft;
    @Autowired DraftQueueService queues;

    private League league(String name) {
        return leagues.all().stream().filter(l -> l.getName().equals(name)).findFirst().orElseThrow();
    }

    private DraftPick turn(League league) {
        return draft.board(league.getId()).stream().filter(p -> p.getStockId() == null).findFirst().orElseThrow();
    }

    @Test
    void alexHasAQueueAndIsNextAgainAfterPicking() {
        League night = league(DemoDataSeeder.DRAFTING_LEAGUE);
        long alex = leagues.teamOf(night.getId(), DemoCast.ALEX.email()).orElseThrow().getId();
        List<String> queue = queues.view(night.getId(), DemoCast.ALEX.email()).tickers();
        assertTrue(queue.size() >= 10, queue.toString());

        draft.pick(night.getId(), DemoCast.ALEX.email(), queue.get(0));
        assertEquals(alex, turn(night).getTeamId());
        assertEquals(3, turn(night).getRound());
        assertTrue(queues.view(leagues.league(league(DemoDataSeeder.OPEN_LEAGUE).getId()).getId(), DemoCast.BLAKE.email())
                .tickers().contains("MSFT"));
    }
}
