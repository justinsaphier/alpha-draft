package com.alphadraft.skeleton.dev;

import static com.alphadraft.skeleton.dev.DemoCast.ALEX;
import static com.alphadraft.skeleton.dev.DemoCast.BLAKE;
import static com.alphadraft.skeleton.dev.DemoCast.CASEY;
import static com.alphadraft.skeleton.dev.DemoCast.DANA;
import static com.alphadraft.skeleton.dev.DemoCast.EMERY;
import static com.alphadraft.skeleton.dev.DemoCast.FINLEY;
import static com.alphadraft.skeleton.dev.DemoCast.GRAY;

import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueMessage;
import com.alphadraft.skeleton.league.LeagueMessageRepository;
import com.alphadraft.skeleton.league.LeagueService;
import com.alphadraft.skeleton.league.Team;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

// Gives each demo league something on its message board. The live scoreboard needs no data of its own:
// Wall Street Showdown has a month under way, and the simulated live prices move it every second.
// Runs once; a league that already has messages is left alone.
@Component
@Profile("dev")
public class DemoLeagueHomeSeeder {

    private record Line(int minutesAgo, DemoCast.Player by, String text) {
    }

    private static final int HOUR = 60;
    private static final int DAY = 24 * HOUR;

    private static final Map<String, List<Line>> CHAT = Map.of(
            DemoDataSeeder.OPEN_LEAGUE, List.of(
                    new Line(4 * DAY, BLAKE, "Welcome in! Draft is set. Tell your friends, we still have seats."),
                    new Line(2 * DAY - 30, DANA, "First time doing this with stocks instead of running backs. Be gentle."),
                    new Line(2 * DAY - 45, CASEY, "Short the hype, go long on boring. That's the whole guide.")),
            DemoDataSeeder.DRAFTING_LEAGUE, List.of(
                    new Line(19, CASEY, "Good luck everyone, may your 2x be ever in your favor"),
                    new Line(9, BLAKE, "Who let the bot have my first choice??")),
            DemoDataSeeder.LIVE_LEAGUE, List.of(
                    new Line(3 * DAY, BLAKE, "Top of the table again. No pressure, everybody."),
                    new Line(3 * DAY - 12, EMERY, "It's a marathon, Blake. A marathon I am currently losing."),
                    new Line(26 * HOUR, CASEY, "Trade's done. Enjoy my tech hype."),
                    new Line(25 * HOUR, BLAKE, "Robbery. I'm telling the commissioner about myself."),
                    new Line(5 * HOUR, DANA, "Anyone else shorting into year end, or just me?"),
                    new Line(2 * HOUR, EMERY, "Just you.")),
            DemoDataSeeder.FINISHED_LEAGUE, List.of(
                    new Line(20 * DAY, CASEY, "GG all. The trophy looks great on my profile."),
                    new Line(20 * DAY - 25, FINLEY, "Should have been longer. The season, and me."),
                    new Line(19 * DAY, GRAY, "Run it back?"),
                    new Line(19 * DAY - 90, ALEX, "Only if Casey promises to get one wrong.")));

    private final LeagueService leagues;
    private final LeagueMessageRepository messages;
    private final DevClock clock;
    private final boolean enabled;

    public DemoLeagueHomeSeeder(LeagueService leagues, LeagueMessageRepository messages, DevClock clock,
                                @Value("${app.dev.seed:true}") boolean enabled) {
        this.leagues = leagues;
        this.messages = messages;
        this.clock = clock;
        this.enabled = enabled;
    }

    // Listeners of equal order run in bean-name order, so this comes after demoDataSeeder.
    @EventListener(ApplicationReadyEvent.class)
    @Order
    public void onReady() {
        if (!enabled) {
            return;
        }
        for (League league : leagues.all()) {
            List<Line> chat = CHAT.get(league.getName());
            if (chat == null || messages.existsByLeagueId(league.getId())) {
                continue;
            }
            for (Line line : chat) {
                leagues.teamOf(league.getId(), line.by().email()).map(Team::getId).ifPresent(teamId -> messages.save(
                        new LeagueMessage(league.getId(), teamId, line.text(),
                                clock.realTime().minus(Duration.ofMinutes(line.minutesAgo())))));
            }
        }
    }
}
