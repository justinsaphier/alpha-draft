package com.alphadraft.skeleton.dev;

import com.alphadraft.skeleton.league.DraftPick;
import com.alphadraft.skeleton.league.DraftQueueService;
import com.alphadraft.skeleton.league.DraftService;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueService;
import com.alphadraft.skeleton.league.LeagueStatus;
import com.alphadraft.skeleton.league.Team;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// Makes Draft Night fun to play alone: Alex has a queue with a few favourites for every round that is
// left, and Blake and Casey draft automatically, so after each of Alex's picks the draft runs straight
// back round to Alex. Blake also has a queue ready in Rookie Open, whose draft is tomorrow. Does nothing
// for a draft that has moved past Alex's second pick, or where Alex already has a queue.
@Component
@Profile("dev")
public class DemoDraftRoomSeeder {

    // Two from each spot, best first. The other drafters reach for stocks from the same lists, so some of
    // these get taken while Alex is waiting.
    static final List<String> ALEX_QUEUE = List.of("GS", "V", "BAC", "ISRG", "COST", "TMO", "FCX", "NEM", "XOM",
            "UBER", "CAT", "GE", "NFLX", "META", "DIS");
    static final List<String> BLAKE_QUEUE = List.of("MSFT", "AAPL", "JPM", "BRK.B", "JNJ", "PG", "XOM", "CAT", "T");

    private static final Logger log = LoggerFactory.getLogger(DemoDraftRoomSeeder.class);

    private final LeagueService leagues;
    private final DraftService draft;
    private final DraftQueueService queues;
    private final boolean enabled;

    public DemoDraftRoomSeeder(LeagueService leagues, DraftService draft, DraftQueueService queues,
                               @Value("${app.dev.seed:true}") boolean enabled) {
        this.leagues = leagues;
        this.draft = draft;
        this.queues = queues;
        this.enabled = enabled;
    }

    // After every ApplicationReadyEvent listener, so DemoDataSeeder has built the leagues.
    @EventListener
    public void onReady(AvailabilityChangeEvent<ReadinessState> event) {
        if (!enabled || event.getState() != ReadinessState.ACCEPTING_TRAFFIC) {
            return;
        }
        try {
            draftNight();
            rookieOpen();
        } catch (RuntimeException e) {
            log.warn("The demo draft queues were not added: {}", e.getMessage());
        }
    }

    private void draftNight() {
        League league = find(DemoDataSeeder.DRAFTING_LEAGUE, LeagueStatus.DRAFTING).orElse(null);
        if (league == null || hasQueue(league, DemoCast.ALEX) || !alexIsInRoundTwo(league)) {
            return;
        }
        queues.replace(league.getId(), DemoCast.ALEX.email(), ALEX_QUEUE);
        draft.setAutodraft(league.getId(), DemoCast.BLAKE.email(), true);
        draft.setAutodraft(league.getId(), DemoCast.CASEY.email(), true);
        log.info("{}: Alex is on the clock with a draft queue; Blake and Casey draft automatically", league.getName());
    }

    private void rookieOpen() {
        League league = find(DemoDataSeeder.OPEN_LEAGUE, LeagueStatus.REGISTRATION).orElse(null);
        if (league != null && !hasQueue(league, DemoCast.BLAKE)) {
            queues.replace(league.getId(), DemoCast.BLAKE.email(), BLAKE_QUEUE);
        }
    }

    private Optional<League> find(String name, LeagueStatus status) {
        return leagues.all().stream().filter(l -> l.getName().equals(name) && l.getStatus() == status).findFirst();
    }

    private boolean hasQueue(League league, DemoCast.Player player) {
        return !queues.view(league.getId(), player.email()).tickers().isEmpty();
    }

    private boolean alexIsInRoundTwo(League league) {
        Team alex = leagues.teamOf(league.getId(), DemoCast.ALEX.email()).orElseThrow();
        List<DraftPick> open = new ArrayList<>(draft.board(league.getId()));
        open.removeIf(pick -> pick.getStockId() != null);
        return !open.isEmpty() && open.get(0).getTeamId() == alex.getId() && open.get(0).getRound() == 2;
    }
}
