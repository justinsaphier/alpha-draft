package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.DailyPriceJpaRepository;
import com.alphadraft.skeleton.repository.StockRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

// What the trade and roster tests share: a clock they can move, prices they can set, and a league of
// three players (Alice, Bob, Carol) and three bots, drafted and ready for a five-month season from
// January 2027. Every test starts on Dec 10, 2026 with every stock at $100.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:roster-moves-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=20000",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.league.draft-check-ms=3600000",
    "app.league.pick-check-ms=3600000",
    "app.league.moves-check-ms=3600000"
})
@Import(MovesTestBase.ClockConfig.class)
abstract class MovesTestBase {

    static final String ALICE = "alice@moves.test";
    static final String BOB = "bob@moves.test";
    static final String CAROL = "carol@moves.test";

    static class MovableClock extends Clock {
        private volatile Instant now = Instant.now();

        void set(String instant) {
            now = Instant.parse(instant);
        }

        void advance(Duration step) {
            now = now.plus(step);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }
    }

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MovableClock movableClock() {
            return new MovableClock();
        }
    }

    @Autowired MovableClock clock;
    @Autowired LeagueService league;
    @Autowired DraftService draft;
    @Autowired CallService calls;
    @Autowired SeasonService season;
    @Autowired RosterService rosters;
    @Autowired TradeService trades;
    @Autowired FreeAgentService freeAgents;
    @Autowired TradeSettingsService settings;
    @Autowired MoveSettler settler;
    @Autowired MoveViews views;
    @Autowired TeamRepository teams;
    @Autowired DraftPickRepository picks;
    @Autowired CallPickRepository callPicks;
    @Autowired PriceSnapshotRepository snapshots;
    @Autowired TradeRepository tradeRows;
    @Autowired WaiverClaimRepository claims;
    @Autowired LeagueTransactionRepository transactions;
    @Autowired StockRepository stocks;
    @Autowired DailyPriceJpaRepository dailyPrices;

    int id;
    Team alice;
    Team bob;
    Team carol;

    @BeforeEach
    void aDraftedLeague() {
        clock.set("2026-12-10T15:00:00Z");
        dailyPrices.deleteAllInBatch();
        prices(LocalDate.of(2026, 9, 1), Map.of());
        prices(LocalDate.of(2026, 12, 9), Map.of());
        draftLeague(5);
    }

    void draftLeague(int months) {
        id = league.create(new LeagueService.Settings("Moves League", 6, null, "2027-01", 90, months)).getId();
        for (String email : List.of(ALICE, BOB, CAROL)) {
            league.join(id, email, email.substring(0, email.indexOf('@')));
            league.accept(id, league.teamOf(id, email).orElseThrow().getId());
        }
        draft.startDraft(id);
        while (league.league(id).getStatus() == LeagueStatus.DRAFTING) {
            DraftPick turn = picks.findFirstByLeagueIdAndStockIdIsNullOrderByOverallAsc(id).orElseThrow();
            draft.pick(id, teams.findById(turn.getTeamId()).orElseThrow().getOwnerEmail(), free(turn.getSpotId(), 0));
        }
        alice = league.teamOf(id, ALICE).orElseThrow();
        bob = league.teamOf(id, BOB).orElseThrow();
        carol = league.teamOf(id, CAROL).orElseThrow();
    }

    Team bot() {
        return league.seatedTeams(id).stream().filter(Team::isBot).findFirst().orElseThrow();
    }

    League current() {
        return league.league(id);
    }

    // The nth stock nobody holds that fits a spot, by ticker.
    String free(int spot, int n) {
        Set<Integer> taken = rosters.rosters(id).held().stream().map(RosterSlot::getStockId).collect(Collectors.toSet());
        return stocks.findAll().stream()
                .filter(s -> RosterSpots.spotForSector(s.getSector()) == spot && !taken.contains(s.getId()))
                .map(Stock::getTicker).sorted().skip(n).findFirst().orElseThrow();
    }

    // The stock a team holds in a spot once agreed moves have taken effect.
    String held(Team team, int spot) {
        return rosters.rosters(id).held(team.getId()).stream().filter(s -> s.getSpotId() == spot).findFirst().orElseThrow().getTicker();
    }

    List<String> rosterIn(Team team, int month) {
        return rosters.rosters(id).teamAt(team.getId(), month).stream().map(RosterSlot::getTicker).toList();
    }

    int stockId(String ticker) {
        return stocks.findAll().stream().filter(s -> s.getTicker().equals(ticker)).findFirst().orElseThrow().getId();
    }

    // Closes every stock at $100 on a day, except the ones given.
    void prices(LocalDate day, Map<String, String> special) {
        dailyPrices.saveAll(stocks.findAll().stream()
                .map(s -> new DailyPrice(s.getId(), day, new BigDecimal(special.getOrDefault(s.getTicker(), "100")), "test"))
                .toList());
    }

    void startSeason() {
        clock.set("2027-01-01T01:00:00Z");
        season.startSeason(id);
    }

    void saveCalls(String email, int month, String levered, String... shorts) {
        long teamId = league.teamOf(id, email).orElseThrow().getId();
        Map<String, String> directions = new HashMap<>();
        rosterIn(teams.findById(teamId).orElseThrow(), month).forEach(t -> directions.put(t, CallService.LONG));
        for (String ticker : shorts) {
            directions.put(ticker, CallService.SHORT);
        }
        calls.save(id, email, month, directions, levered);
    }

    CallPick call(Team team, int month, String ticker) {
        return callPicks.findByTeamIdAndMonthIndex(team.getId(), month).stream()
                .filter(p -> p.getTicker().equals(ticker)).findFirst().orElseThrow();
    }

    Trade offer(Team from, Team to, int... spots) {
        List<String> give = java.util.Arrays.stream(spots).mapToObj(spot -> held(from, spot)).toList();
        List<String> get = java.util.Arrays.stream(spots).mapToObj(spot -> held(to, spot)).toList();
        return trades.propose(id, from, to.getId(), give, get, null, null);
    }

    Trade reload(Trade trade) {
        return tradeRows.findById(trade.getId()).orElseThrow();
    }

    static void refused(int status, String messagePart, Executable action) {
        LeagueException e = assertThrows(LeagueException.class, action);
        assertEquals(status, e.getStatus().value(), e.getMessage());
        org.junit.jupiter.api.Assertions.assertTrue(e.getMessage().contains(messagePart), "said: " + e.getMessage());
    }
}
