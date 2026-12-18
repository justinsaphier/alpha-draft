package com.alphadraft.skeleton.dev;

import static com.alphadraft.skeleton.dev.DemoCast.ALEX;
import static com.alphadraft.skeleton.dev.DemoCast.BLAKE;
import static com.alphadraft.skeleton.dev.DemoCast.CASEY;
import static com.alphadraft.skeleton.dev.DemoCast.DANA;
import static com.alphadraft.skeleton.dev.DemoCast.EMERY;
import static com.alphadraft.skeleton.dev.DemoCast.FINLEY;
import static com.alphadraft.skeleton.dev.DemoCast.GRAY;

import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueService;
import com.alphadraft.skeleton.league.LeagueStatus;
import com.alphadraft.skeleton.league.Team;
import com.alphadraft.skeleton.league.TeamRepository;
import com.alphadraft.skeleton.league.TeamStatus;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

// The first time dev mode starts, fills the dev database with demo players and one league in each phase:
//   Rookie Open           REGISTRATION  three players in, seats open, Emery waiting for the admin, draft tomorrow
//   Draft Night           DRAFTING      round 2 under way and Alex on the clock, with an hour to pick
//   Wall Street Showdown  IN_SEASON     three months scored, this month live, Alex still owes next month's calls
//   Founders Cup          COMPLETE      a finished season; Casey holds the trophy
// Each league is played out through the real services while the dev clock replays the past, so every
// date, pick, score and log line is one the app itself could have produced. It all happens in one
// transaction: either every demo league exists or none does. Once they exist, a start only brings the
// simulated prices up to date (and closes any month that ended meanwhile).
//
// To add a scenario: write one method like those below from DemoSteps, call it from seed() (scenarios
// that use prices must run in date order, since prices only move forward), and add its league name to
// LEAGUE_NAMES. Add new people to DemoCast.
@Component
@Profile("dev")
public class DemoDataSeeder {

    public static final String OPEN_LEAGUE = "Rookie Open";
    public static final String DRAFTING_LEAGUE = "Draft Night";
    public static final String LIVE_LEAGUE = "Wall Street Showdown";
    public static final String FINISHED_LEAGUE = "Founders Cup";
    public static final List<String> LEAGUE_NAMES = List.of(OPEN_LEAGUE, DRAFTING_LEAGUE, LIVE_LEAGUE, FINISHED_LEAGUE);

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final ZoneId NEW_YORK = FakeClosingPriceProvider.MARKET_ZONE;
    // Seeds the league's shared Random (bot picks and bot calls), so a reset on the same day rebuilds
    // the same leagues.
    private static final long SEED = 20261217L;

    private final DemoSteps steps;
    private final DevClock clock;
    private final DevPriceHistory history;
    private final DevLogNotifier notifier;
    private final LeagueService leagues;
    private final TeamRepository teams;
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transactions;
    private final Random random;
    private final boolean enabled;
    private final String adminEmail;
    private final String frontendUrl;

    public DemoDataSeeder(DemoSteps steps, DevClock clock, DevPriceHistory history, DevLogNotifier notifier,
                          LeagueService leagues, TeamRepository teams, UserRepository users, PasswordEncoder passwords,
                          TransactionTemplate transactions, Random random,
                          @Value("${app.dev.seed:true}") boolean enabled,
                          @Value("${app.admin.email:}") String adminEmail,
                          @Value("${app.frontend-url:${app.cors.allowed-origin:http://localhost:5173}}") String frontendUrl) {
        this.steps = steps;
        this.clock = clock;
        this.history = history;
        this.notifier = notifier;
        this.leagues = leagues;
        this.teams = teams;
        this.users = users;
        this.passwords = passwords;
        this.transactions = transactions;
        this.random = random;
        this.enabled = enabled;
        this.adminEmail = adminEmail == null ? "" : adminEmail.trim().toLowerCase();
        this.frontendUrl = frontendUrl;
    }

    // Runs after the stock list, the admin account and the first league are in place.
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!enabled) {
            return;
        }
        try {
            if (demoLeaguesExist()) {
                history.catchUp();
                log.info("Dev demo data is in place. Sign in at {} as {} (password \"{}\"). Start with "
                        + "app.dev.reset=true to rebuild it.", frontendUrl, ALEX.email(), DemoCast.PASSWORD);
                return;
            }
            long started = System.nanoTime();
            notifier.quietly(() -> transactions.execute(status -> {
                seed();
                return null;
            }));
            log.info(banner(Duration.ofNanos(System.nanoTime() - started)));
        } catch (RuntimeException e) {
            log.error("Could not create the dev demo data; the dev database was left as it was", e);
        } finally {
            clock.backToRealTime();
        }
    }

    public boolean demoLeaguesExist() {
        return leagues.all().stream().anyMatch(league -> LEAGUE_NAMES.contains(league.getName()));
    }

    void seed() {
        ZonedDateTime now = clock.realTime().atZone(NEW_YORK);
        YearMonth thisMonth = YearMonth.from(now);
        accounts();
        steps.openMarket(thisMonth.minusMonths(9).atDay(1));
        foundersCup(thisMonth.minusMonths(7));
        wallStreetShowdown(thisMonth.minusMonths(3), now);
        rookieOpen(now);
        draftNight(now);
        steps.pricesThrough(FakeClosingPriceProvider.lastCompletedSession(clock.realTime()));
    }

    private void accounts() {
        String hash = passwords.encode(DemoCast.PASSWORD);
        for (DemoCast.Player player : DemoCast.PLAYERS) {
            User user = users.findByEmail(player.email())
                    .orElseGet(() -> users.save(new User(player.email(), hash, Role.PLAYER)));
            if (user.getDisplayName() == null) {
                user.updateProfile(player.displayName(), player.bio(), player.credentials());
            }
        }
        users.findByEmail(adminEmail).filter(admin -> admin.getDisplayName() == null)
                .ifPresent(admin -> admin.updateProfile(DemoCast.ADMIN_NAME, "Runs the demo leagues.", null));
    }

    // A finished three-month season. Casey reads every month right and takes the trophy.
    private void foundersCup(YearMonth first) {
        random.setSeed(SEED + 1);
        LocalDate opening = first.atDay(1);
        steps.jumpTo(at(opening.minusDays(24), 10));
        League league = leagues.create(new LeagueService.Settings(FINISHED_LEAGUE, 8, null, first.toString(), 90, 3));
        List<DemoCast.Player> players = List.of(ALEX, BLAKE, CASEY, DANA, FINLEY, GRAY);
        Map<DemoCast.Player, Double> skill = Map.of(CASEY, 1.0, FINLEY, 0.65, ALEX, 0.6, BLAKE, 0.55, DANA, 0.5,
                GRAY, 0.45);
        signUp(league, players, opening.minusDays(23));
        steps.runWholeDraft(league, at(opening.minusDays(8), 20));
        playSeason(league, players, skill, Map.of(), first, 3);
    }

    // A six-month season three months in: this month is live and calls for next month are open. Emery
    // missed the second month's deadline and was carried over. Everyone but Alex has sent next month's
    // calls, so Alex has something to do.
    private void wallStreetShowdown(YearMonth first, ZonedDateTime now) {
        random.setSeed(SEED + 2);
        LocalDate opening = first.atDay(1);
        steps.jumpTo(at(opening.minusDays(24), 10));
        League league = leagues.create(new LeagueService.Settings(LIVE_LEAGUE, 8, null, first.toString(), 90, 6));
        List<DemoCast.Player> players = List.of(ALEX, BLAKE, CASEY, DANA, EMERY);
        Map<DemoCast.Player, Double> skill = Map.of(BLAKE, 0.75, ALEX, 0.65, CASEY, 0.6, DANA, 0.5, EMERY, 0.45);
        signUp(league, players, opening.minusDays(23));
        steps.runWholeDraft(league, at(opening.minusDays(7), 20));
        playSeason(league, players, skill, Map.of(1, EMERY), first, 3);
        callsBetween(league, List.of(BLAKE, CASEY, DANA, EMERY), 4, skill, steps.now(), now);
    }

    // Sign-ups are open: three players are in, Emery is waiting for the admin, and the draft is about a
    // day away. Alex has not joined, so joining can be tried as Alex. Takes over the empty league every
    // new install starts with, instead of leaving it beside the demo leagues.
    private void rookieOpen(ZonedDateTime now) {
        random.setSeed(SEED + 3);
        steps.jumpTo(now.minusDays(6));
        Instant draftAt = now.plusDays(1).truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant();
        LeagueService.Settings settings = new LeagueService.Settings(OPEN_LEAGUE, 8, draftAt,
                YearMonth.from(now).plusMonths(1).toString(), 90, 3);
        League league = untouchedStarterLeague()
                .map(starter -> leagues.updateSettings(starter.getId(), settings))
                .orElseGet(() -> leagues.create(settings));
        steps.joinAndGetAccepted(league, BLAKE, now.minusDays(5), Duration.ofHours(2));
        steps.joinAndGetAccepted(league, CASEY, now.minusDays(4), Duration.ofMinutes(50));
        steps.joinAndGetAccepted(league, DANA, now.minusDays(2), Duration.ofHours(3));
        steps.requestToJoin(league, EMERY, now.minusHours(5));
    }

    // The draft started twenty minutes ago and Alex is on the clock in round 2. The pick timer is an hour
    // (the admin screen allows at most ten minutes) so there is time to open the draft room; when it runs
    // out, the app picks for Alex and the clock moves on, as it would for anyone.
    private void draftNight(ZonedDateTime now) {
        steps.jumpTo(now.minusDays(2));
        League league = leagues.create(new LeagueService.Settings(DRAFTING_LEAGUE, 8, null,
                YearMonth.from(now).plusMonths(1).toString(), 90, 3));
        league.setPickSeconds(3600);
        steps.joinAndGetAccepted(league, ALEX, now.minusHours(47), Duration.ofMinutes(30));
        steps.joinAndGetAccepted(league, BLAKE, now.minusHours(40), Duration.ofHours(1));
        steps.joinAndGetAccepted(league, CASEY, now.minusHours(30), Duration.ofMinutes(20));
        draftOrderPutting(league, ALEX, 5);
        long alexTeam = steps.teamOf(league, ALEX).getId();
        steps.runDraft(league, now.minusMinutes(20), Duration.ofMinutes(2),
                next -> next.getTeamId() == alexTeam && next.getRound() == 2);
    }

    // Everyone joins on one day, a few hours apart, and the admin accepts each request soon after.
    private void signUp(League league, List<DemoCast.Player> players, LocalDate day) {
        for (int i = 0; i < players.size(); i++) {
            steps.joinAndGetAccepted(league, players.get(i), at(day, 8).plusHours(3L * i),
                    Duration.ofMinutes(25 + 10L * i));
        }
    }

    // Plays a season from the end of the draft: calls before each month, the month's prices, and the
    // evening close once the month is over. skips names a player who misses one month's deadline (by
    // month) and is carried over.
    private void playSeason(League league, List<DemoCast.Player> players, Map<DemoCast.Player, Double> skill,
                            Map<Integer, DemoCast.Player> skips, YearMonth first, int monthsToClose) {
        LocalDate opening = first.atDay(1);
        callsBetween(league, without(players, skips.get(0)), 0, skill, at(opening.minusDays(6), 19),
                at(opening.minusDays(2), 22));
        steps.pricesThrough(opening.minusDays(1));
        steps.startSeason(league, at(opening.minusDays(1), 21));
        for (int month = 0; month < monthsToClose; month++) {
            YearMonth calendar = first.plusMonths(month);
            if (month + 1 < league.getSeasonMonths()) {
                callsBetween(league, without(players, skips.get(month + 1)), month + 1, skill,
                        at(calendar.atDay(17), 19), at(calendar.atDay(26), 22));
            }
            steps.pricesThrough(calendar.atEndOfMonth());
            steps.closeMonth(league, at(calendar.plusMonths(1).atDay(1), 20));
        }
    }

    // Each player sends their calls at a different moment between from and to.
    private void callsBetween(League league, List<DemoCast.Player> players, int month,
                              Map<DemoCast.Player, Double> skill, ZonedDateTime from, ZonedDateTime to) {
        long span = Math.max(0, Duration.between(from, to).toMinutes());
        for (int i = 0; i < players.size(); i++) {
            ZonedDateTime when = from.plusMinutes(span * (i + 1) / (players.size() + 1));
            steps.submitCalls(league, players.get(i), month, skill.getOrDefault(players.get(i), 0.5), when);
        }
    }

    // The draft order is a shuffle with the league's shared Random. Seeding it just before the draft
    // puts the player at this position in round 1 (1 is first).
    private void draftOrderPutting(League league, DemoCast.Player player, int position) {
        List<Team> accepted = teams.findByLeagueIdAndStatusIn(league.getId(), List.of(TeamStatus.ACCEPTED));
        int index = -1;
        for (int i = 0; i < accepted.size(); i++) {
            if (player.email().equalsIgnoreCase(accepted.get(i).getOwnerEmail())) {
                index = i;
            }
        }
        for (long seed = SEED; ; seed++) {
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < league.getLeagueSize(); i++) {
                order.add(i);
            }
            Collections.shuffle(order, new Random(seed));
            if (order.get(position - 1) == index) {
                random.setSeed(seed);
                return;
            }
        }
    }

    private Optional<League> untouchedStarterLeague() {
        return leagues.all().stream()
                .filter(league -> League.DEFAULT_NAME.equals(league.getName()))
                .filter(league -> league.getStatus() == LeagueStatus.REGISTRATION)
                .filter(league -> teams.countByLeagueId(league.getId()) == 0)
                .findFirst();
    }

    private static List<DemoCast.Player> without(List<DemoCast.Player> players, DemoCast.Player left) {
        return players.stream().filter(player -> !player.equals(left)).toList();
    }

    private static ZonedDateTime at(LocalDate day, int hour) {
        return day.atTime(hour, 0).atZone(NEW_YORK);
    }

    private String banner(Duration took) {
        String live = YearMonth.from(clock.realTime().atZone(NEW_YORK)).getMonth()
                .getDisplayName(TextStyle.FULL, Locale.US);
        StringBuilder out = new StringBuilder("Dev demo data is ready (" + took.toMillis() / 100 / 10.0 + " s). Open "
                + frontendUrl + " and sign in with any of these; the password is \"" + DemoCast.PASSWORD + "\":\n");
        out.append(String.format("  %-24s %s%n", adminEmail, DemoCast.ADMIN_NAME + " (admin)"));
        for (DemoCast.Player player : DemoCast.PLAYERS) {
            out.append(String.format("  %-24s %s%n", player.email(), player.displayName()));
        }
        out.append("Leagues: ").append(OPEN_LEAGUE).append(" (sign-ups open, draft tomorrow), ")
                .append(DRAFTING_LEAGUE).append(" (round 2, Alex on the clock), ")
                .append(LIVE_LEAGUE).append(" (").append(live).append(" live), ")
                .append(FINISHED_LEAGUE).append(" (season over).");
        return out.toString();
    }
}
