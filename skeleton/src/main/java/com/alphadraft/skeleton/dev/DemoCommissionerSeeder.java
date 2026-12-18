package com.alphadraft.skeleton.dev;

import com.alphadraft.skeleton.league.InviteCodes;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueRepository;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// Gives two of the demo leagues a commissioner, so running a league can be tried without the site admin:
// Blake runs Rookie Open (Emery's request is waiting for an answer) and Alex runs Draft Night. The other
// two stay with the site admin, like leagues from before there were commissioners. Also makes sure
// every demo league has an invite code. Runs on every start and changes nothing once it is done, or
// once someone else has been given the job.
@Component
@Profile("dev")
public class DemoCommissionerSeeder {

    static final Map<String, DemoCast.Player> COMMISSIONERS = Map.of(
            DemoDataSeeder.OPEN_LEAGUE, DemoCast.BLAKE,
            DemoDataSeeder.DRAFTING_LEAGUE, DemoCast.ALEX);

    private static final Logger log = LoggerFactory.getLogger(DemoCommissionerSeeder.class);

    private final LeagueRepository leagues;
    private final InviteCodes inviteCodes;
    private final boolean enabled;

    public DemoCommissionerSeeder(LeagueRepository leagues, InviteCodes inviteCodes,
                                  @Value("${app.dev.seed:true}") boolean enabled) {
        this.leagues = leagues;
        this.inviteCodes = inviteCodes;
        this.enabled = enabled;
    }

    // Spring Boot says it accepts traffic only after every ApplicationReadyEvent listener has finished,
    // so DemoDataSeeder has always built the leagues by now.
    @EventListener
    public void onReady(AvailabilityChangeEvent<ReadinessState> event) {
        if (!enabled || event.getState() != ReadinessState.ACCEPTING_TRAFFIC) {
            return;
        }
        inviteCodes.backfill();
        for (League league : leagues.findAll()) {
            DemoCast.Player commissioner = COMMISSIONERS.get(league.getName());
            if (commissioner != null && league.getCommissionerEmail() == null) {
                league.setCommissionerEmail(commissioner.email());
                leagues.save(league);
            }
            if (DemoDataSeeder.LEAGUE_NAMES.contains(league.getName())) {
                log.info("{}: invite code {}", league.getName(), league.getInviteCode());
            }
        }
    }
}
