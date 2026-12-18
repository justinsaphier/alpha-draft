package com.alphadraft.skeleton.dev;

import static com.alphadraft.skeleton.dev.DemoCast.ALEX;
import static com.alphadraft.skeleton.dev.DemoCast.BLAKE;
import static com.alphadraft.skeleton.dev.DemoCast.CASEY;
import static com.alphadraft.skeleton.dev.DemoCast.DANA;
import static com.alphadraft.skeleton.dev.DemoCast.EMERY;

import com.alphadraft.skeleton.league.FreeAgentService;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueRosters;
import com.alphadraft.skeleton.league.LeagueService;
import com.alphadraft.skeleton.league.LeagueStatus;
import com.alphadraft.skeleton.league.RosterService;
import com.alphadraft.skeleton.league.RosterSlot;
import com.alphadraft.skeleton.league.RosterSpots;
import com.alphadraft.skeleton.league.Team;
import com.alphadraft.skeleton.league.Trade;
import com.alphadraft.skeleton.league.TradeRepository;
import com.alphadraft.skeleton.league.TradeService;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.StockRepository;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

// Adds trades and roster moves to the live demo league (DemoDataSeeder builds it first): a trade
// that went through yesterday, a stock Dana dropped that is now on waivers, an offer from Blake
// waiting for Alex's answer, and one from Alex waiting for Emery's. Runs once; a league that
// already has trades is left alone.
@Component
@Profile("dev")
public class DemoTradesSeeder {

    private static final Logger log = LoggerFactory.getLogger(DemoTradesSeeder.class);

    private final LeagueService leagues;
    private final RosterService rosters;
    private final TradeService trades;
    private final TradeRepository tradeRows;
    private final FreeAgentService freeAgents;
    private final StockRepository stocks;
    private final DevClock clock;
    private final DevLogNotifier notifier;
    private final TransactionTemplate transactions;
    private final boolean enabled;

    public DemoTradesSeeder(LeagueService leagues, RosterService rosters, TradeService trades, TradeRepository tradeRows,
                            FreeAgentService freeAgents, StockRepository stocks, DevClock clock, DevLogNotifier notifier,
                            TransactionTemplate transactions, @Value("${app.dev.seed:true}") boolean enabled) {
        this.leagues = leagues;
        this.rosters = rosters;
        this.trades = trades;
        this.tradeRows = tradeRows;
        this.freeAgents = freeAgents;
        this.stocks = stocks;
        this.clock = clock;
        this.notifier = notifier;
        this.transactions = transactions;
        this.enabled = enabled;
    }

    // Listeners of equal order run in bean-name order, so this comes after demoDataSeeder.
    @EventListener(ApplicationReadyEvent.class)
    @Order
    public void onReady() {
        League live = leagues.all().stream()
                .filter(league -> DemoDataSeeder.LIVE_LEAGUE.equals(league.getName()) && league.getStatus() == LeagueStatus.IN_SEASON)
                .findFirst().orElse(null);
        if (!enabled || live == null || tradeRows.existsByLeagueId(live.getId())) {
            return;
        }
        try {
            notifier.quietly(() -> transactions.execute(status -> {
                seed(live.getId());
                return null;
            }));
        } catch (RuntimeException e) {
            log.warn("No demo trades were added: {}", e.getMessage());
        } finally {
            clock.backToRealTime();
        }
    }

    private void seed(int leagueId) {
        hoursAgo(30);
        Trade agreed = offer(leagueId, CASEY, BLAKE, "I have too much tech hype. Swap?", 1);
        hoursAgo(27);
        trades.accept(leagueId, agreed.getId(), team(leagueId, BLAKE));

        hoursAgo(20);
        freeAgents.add(leagueId, team(leagueId, DANA), freeAgent(leagueId, 4), held(leagueId, DANA, 4));

        hoursAgo(6);
        offer(leagueId, ALEX, EMERY, null, 5);
        hoursAgo(3);
        offer(leagueId, BLAKE, ALEX, "Your defensive name for mine. Good for both of us before next month?", 3);
    }

    private void hoursAgo(int hours) {
        clock.replayAt(clock.realTime().minus(Duration.ofHours(hours)));
    }

    private Trade offer(int leagueId, DemoCast.Player from, DemoCast.Player to, String message, int spot) {
        return trades.propose(leagueId, team(leagueId, from), team(leagueId, to).getId(), List.of(held(leagueId, from, spot)),
                List.of(held(leagueId, to, spot)), message, null);
    }

    private Team team(int leagueId, DemoCast.Player player) {
        return leagues.teamOf(leagueId, player.email()).orElseThrow();
    }

    private String held(int leagueId, DemoCast.Player player, int spot) {
        return rosters.rosters(leagueId).held(team(leagueId, player).getId()).stream()
                .filter(slot -> slot.getSpotId() == spot).findFirst().orElseThrow().getTicker();
    }

    private String freeAgent(int leagueId, int spot) {
        LeagueRosters all = rosters.rosters(leagueId);
        Set<Integer> taken = all.held().stream().map(RosterSlot::getStockId).collect(Collectors.toSet());
        return DemoCast.FAVOURITES.get(spot).stream()
                .filter(ticker -> stocks.findAll().stream()
                        .anyMatch(stock -> stock.getTicker().equals(ticker) && !taken.contains(stock.getId())))
                .findFirst()
                .orElseGet(() -> stocks.findAll().stream()
                        .filter(stock -> RosterSpots.spotForSector(stock.getSector()) == spot && !taken.contains(stock.getId()))
                        .map(Stock::getTicker).sorted().findFirst().orElseThrow());
    }
}
