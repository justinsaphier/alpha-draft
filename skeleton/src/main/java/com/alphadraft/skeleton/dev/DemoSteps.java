package com.alphadraft.skeleton.dev;

import com.alphadraft.skeleton.league.CallService;
import com.alphadraft.skeleton.league.DraftPick;
import com.alphadraft.skeleton.league.DraftPickRepository;
import com.alphadraft.skeleton.league.DraftService;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueService;
import com.alphadraft.skeleton.league.RosterSpots;
import com.alphadraft.skeleton.league.SeasonService;
import com.alphadraft.skeleton.league.Team;
import com.alphadraft.skeleton.league.TeamRepository;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.StockRepository;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// What the demo players do, step by step, through the same services the app's buttons call, at the
// moment the dev clock is replaying. New scenarios should be built from these steps (or new ones like
// them) rather than by writing rows directly, so the demo data always obeys the league's rules.
@Component
@Profile("dev")
public class DemoSteps {

    private final DevClock clock;
    private final LeagueService leagues;
    private final DraftService draft;
    private final CallService calls;
    private final SeasonService season;
    private final TeamRepository teams;
    private final DraftPickRepository draftPicks;
    private final StockRepository stocks;
    private final FakeClosingPriceProvider prices;
    private final DevPriceHistory history;

    // The first day of simulated price history, set by openMarket. Seeding runs on one thread.
    private LocalDate marketOpened;

    public DemoSteps(DevClock clock, LeagueService leagues, DraftService draft, CallService calls, SeasonService season,
                     TeamRepository teams, DraftPickRepository draftPicks, StockRepository stocks,
                     FakeClosingPriceProvider prices, DevPriceHistory history) {
        this.clock = clock;
        this.leagues = leagues;
        this.draft = draft;
        this.calls = calls;
        this.season = season;
        this.teams = teams;
        this.draftPicks = draftPicks;
        this.stocks = stocks;
        this.prices = prices;
        this.history = history;
    }

    // Time travel. Each scenario starts with jumpTo; inside a scenario time only moves forward, and
    // never past the real time.

    public void jumpTo(ZonedDateTime when) {
        clock.replayAt(when.toInstant());
    }

    public void moveTo(ZonedDateTime when) {
        if (when.toInstant().isAfter(clock.instant())) {
            clock.replayAt(when.toInstant());
        }
    }

    public void wait(Duration step) {
        clock.advance(step);
    }

    public ZonedDateTime now() {
        return clock.instant().atZone(FakeClosingPriceProvider.MARKET_ZONE);
    }

    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), FakeClosingPriceProvider.MARKET_ZONE);
    }

    // Joining. The admin accepts a request a little while after it arrives.

    public Team requestToJoin(League league, DemoCast.Player player, ZonedDateTime when) {
        moveTo(when);
        return leagues.join(league.getId(), player.email(), player.teamName());
    }

    public Team joinAndGetAccepted(League league, DemoCast.Player player, ZonedDateTime when, Duration adminDelay) {
        Team team = requestToJoin(league, player, when);
        wait(adminDelay);
        return leagues.accept(league.getId(), team.getId());
    }

    // Drafting. startDraft lets the bots pick up to the first player; the players then pick their
    // favourites until stopBefore says the next pick should be left open, or the draft is over.

    public void runDraft(League league, ZonedDateTime start, Duration thinking, Predicate<DraftPick> stopBefore) {
        moveTo(start);
        draft.startDraft(league.getId());
        while (true) {
            Optional<DraftPick> next = draftPicks.findFirstByLeagueIdAndStockIdIsNullOrderByOverallAsc(league.getId());
            if (next.isEmpty() || stopBefore.test(next.get())) {
                return;
            }
            Team team = teams.findById(next.get().getTeamId()).orElseThrow();
            if (team.isBot()) {
                throw new IllegalStateException("A bot is waiting to pick in " + league.getName());
            }
            wait(thinking.plusSeconds(next.get().getOverall() * 7L % 30));
            draft.pick(league.getId(), team.getOwnerEmail(), favouriteAvailable(league, team, next.get().getSpotId()));
        }
    }

    public void runWholeDraft(League league, ZonedDateTime start) {
        runDraft(league, start, Duration.ofSeconds(25), pick -> false);
    }

    public Team teamOf(League league, DemoCast.Player player) {
        return leagues.teamOf(league.getId(), player.email()).orElseThrow();
    }

    private String favouriteAvailable(League league, Team team, int spotId) {
        Set<Integer> taken = new HashSet<>();
        for (DraftPick pick : draftPicks.findByLeagueIdOrderByOverallAsc(league.getId())) {
            if (pick.getStockId() != null) {
                taken.add(pick.getStockId());
            }
        }
        Map<String, Stock> eligible = new HashMap<>();
        for (Stock stock : stocks.findAll()) {
            if (RosterSpots.spotForSector(stock.getSector()) == spotId && !taken.contains(stock.getId())) {
                eligible.put(stock.getTicker(), stock);
            }
        }
        List<String> favourites = DemoCast.FAVOURITES.get(spotId);
        int start = (int) ((team.getOwnerEmail().hashCode() & 0x7fffffff) % favourites.size());
        for (int i = 0; i < favourites.size(); i++) {
            String ticker = favourites.get((start + i) % favourites.size());
            if (eligible.containsKey(ticker)) {
                return ticker;
            }
        }
        return eligible.keySet().stream().min(Comparator.naturalOrder())
                .orElseThrow(() -> new IllegalStateException("No stock left for spot " + spotId));
    }

    // Calls. skill is how often a call turns out right (0.5 is a coin flip, 1 is never wrong). The demo
    // knows the simulated prices ahead of time, so it can give each player a believable record; a right
    // call is long on a stock that will rise and short on one that will fall, and a skilled player puts
    // the 2x on the biggest move they called right.

    public void submitCalls(League league, DemoCast.Player player, int month, double skill, ZonedDateTime when) {
        moveTo(when);
        Team team = teamOf(league, player);
        List<String> tickers = calls.rosterTickers(team.getId());
        YearMonth target = YearMonth.parse(league.getFirstMonth()).plusMonths(month);
        LocalDate startSession = FakeClosingPriceProvider.sessionOnOrBefore(target.atDay(1).minusDays(1));
        LocalDate endSession = FakeClosingPriceProvider.sessionOnOrBefore(target.atEndOfMonth());
        Random luck = new Random((league.getName() + "|" + player.email() + "|" + month).hashCode());
        Map<String, String> directions = new HashMap<>();
        String levered = null;
        double biggest = -1;
        for (String ticker : tickers) {
            double move = prices.close(ticker, endSession).doubleValue() / prices.close(ticker, startSession).doubleValue() - 1;
            boolean right = luck.nextDouble() < skill;
            directions.put(ticker, (move >= 0) == right ? CallService.LONG : CallService.SHORT);
            if (right && Math.abs(move) > biggest) {
                biggest = Math.abs(move);
                levered = ticker;
            }
        }
        if (levered == null) {
            levered = tickers.get(luck.nextInt(tickers.size()));
        }
        calls.save(league.getId(), player.email(), month, directions, levered);
    }

    // The market and the season. openMarket clears any closes from that day on, so the replay can write
    // them again in order: a month is scored on the latest close at the time, so prices must never run
    // ahead of the story. Rewritten closes are identical, since the simulation depends only on the date.

    public void openMarket(LocalDate firstDay) {
        history.deleteFrom(firstDay);
        marketOpened = firstDay;
    }

    public void pricesThrough(LocalDate day) {
        if (marketOpened == null) {
            throw new IllegalStateException("Call openMarket first");
        }
        history.fill(marketOpened, FakeClosingPriceProvider.sessionOnOrBefore(day));
    }

    public void startSeason(League league, ZonedDateTime when) {
        moveTo(when);
        season.startSeason(league.getId());
    }

    // Closes the live month the way the evening job does once the month's prices are in.
    public void closeMonth(League league, ZonedDateTime when) {
        moveTo(when);
        if (!season.finalizeIfDue(league.getId(), today())) {
            throw new IllegalStateException(league.getName() + ": the month could not be closed on " + today());
        }
    }
}
