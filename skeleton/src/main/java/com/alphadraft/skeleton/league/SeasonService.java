package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.repository.StockRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import java.time.YearMonth;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// One league's season: starts it, closes each month from the price feed, scores every team, and
// lets an admin correct a price. Month -1 is the season's starting price; month m is the price at
// the end of month m, which is also the start price of month m+1.
@Service
public class SeasonService {

    // One line of the league table. Rank counts finished months only. previousRank is the rank before the
    // last finished month, so previousRank - rank is how many places that month moved the team; it is null
    // until two months are finished. lastMonthPoints are from the last finished month, and bestMonth is
    // the 0-based season month behind best; both are null before any month is finished.
    public record StandingRow(int rank, long teamId, String name, String color, boolean bot,
                              List<Double> monthly, Double live, double total, double best,
                              Integer previousRank, Double lastMonthPoints, Integer bestMonth) {
    }

    // The table and, while a month is live, every team's calls for it priced at the latest closes.
    public record LiveBoard(List<StandingRow> standings, Map<Long, List<LiveRow>> calls) {
    }

    // Everything scoring a whole league needs, read once. live is empty unless a month is live.
    private record Book(League league, List<Team> teams, LeagueRosters held,
                        Map<Long, Map<Integer, List<CallPick>>> calls, Map<String, PriceSnapshot> snapshots,
                        Map<Integer, DailyPrice> live) {

        List<CallPick> callsOf(long teamId, int month) {
            return calls.getOrDefault(teamId, Map.of()).getOrDefault(month, List.of());
        }
    }

    // Ties go to the team with the better best month, then to the team that joined the league first, so
    // the order is the same on every request.
    private static final Comparator<StandingRow> TABLE_ORDER = Comparator.comparingDouble(StandingRow::total).reversed()
            .thenComparing(Comparator.comparingDouble(StandingRow::best).reversed())
            .thenComparingLong(StandingRow::teamId);

    private static final Logger log = LoggerFactory.getLogger(SeasonService.class);

    // The least time between the end of the draft and a season that starts by itself.
    static final Duration TIME_FOR_CALLS = Duration.ofDays(1);
    // A close this long before the month is too old to count from. Covers a long holiday weekend.
    private static final int STALE_START_DAYS = 6;

    public record LiveRow(String ticker, String name, String direction, boolean levered, BigDecimal startPrice,
                          BigDecimal livePrice, double returnPct, double points) {
    }

    private final LeagueService league;
    private final LeagueNotifications notifications;
    private final CallService calls;
    private final CallPickRepository callPicks;
    private final RosterService rosters;
    private final PriceSnapshotRepository snapshots;
    private final DailyPriceRepository prices;
    private final StockRepository stocks;
    private final TeamRepository teams;
    private final TrophyRepository trophies;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final RosterPrices rosterPrices;
    private final LeagueAuditRepository audit;

    public SeasonService(LeagueService league, LeagueNotifications notifications, CallService calls,
                         CallPickRepository callPicks, RosterService rosters,
                         PriceSnapshotRepository snapshots, DailyPriceRepository prices, StockRepository stocks,
                         TeamRepository teams, TrophyRepository trophies, Clock clock,
                         ApplicationEventPublisher events, RosterPrices rosterPrices, LeagueAuditRepository audit) {
        this.rosterPrices = rosterPrices;
        this.audit = audit;
        this.teams = teams;
        this.trophies = trophies;
        this.clock = clock;
        this.league = league;
        this.notifications = notifications;
        this.calls = calls;
        this.callPicks = callPicks;
        this.rosters = rosters;
        this.events = events;
        this.snapshots = snapshots;
        this.prices = prices;
        this.stocks = stocks;
    }

    // Starting by hand: points count from the latest closing prices.
    @Transactional
    public void startSeason(int leagueId) {
        startSeason(leagueId, latestByStockId());
    }

    // Starts the season by itself once its first month has begun, with points counting from the last close
    // before the month. Players always get a day to set their calls: after a draft that ended late, the
    // season starts a day later, from the latest close. A league whose first month has gone by altogether
    // is left to its commissioner. Returns false (and changes nothing) when it is not time.
    @Transactional
    public boolean startIfDue(int leagueId) {
        League current = rosters.lock(leagueId);
        if (current.getStatus() != LeagueStatus.PRESEASON || current.getFirstMonth() == null) {
            return false;
        }
        Instant now = clock.instant();
        YearMonth first = LeagueService.parseMonth(current.getFirstMonth());
        if (!YearMonth.from(now.atZone(MoveCalendar.MARKET_ZONE)).equals(first)) {
            return false;
        }
        Instant monthStart = first.atDay(1).atStartOfDay(MoveCalendar.MARKET_ZONE).toInstant();
        Instant drafted = audit.findFirstByLeagueIdAndActionOrderByAtDesc(leagueId, "DRAFT").map(LeagueAudit::getAt)
                .orElse(Instant.EPOCH);
        if (now.isBefore(drafted.plus(TIME_FOR_CALLS))) {
            return false;
        }
        List<Integer> held = scoredStocks(current, 0).stream().map(RosterStock::stockId).toList();
        Map<Integer, DailyPrice> start = drafted.isBefore(monthStart)
                ? rosterPrices.lastCloses(held, first.atDay(1).minusDays(1)) : latestByStockId();
        LocalDate fresh = first.atDay(1).minusDays(STALE_START_DAYS);
        for (Integer stockId : held) {
            DailyPrice price = start.get(stockId);
            if (price == null || price.getTradeDate().isBefore(fresh)) {
                log.warn("{}: season not started automatically: stock {} has no current price yet", current.getName(), stockId);
                return false;
            }
        }
        startSeason(leagueId, start);
        return true;
    }

    private void startSeason(int leagueId, Map<Integer, DailyPrice> latest) {
        League current = rosters.lock(leagueId);
        LeagueService.requireStatus(current, LeagueStatus.PRESEASON, "The season can start once the draft is over.");
        if (current.getFirstMonth() == null) {
            throw new LeagueException(HttpStatus.CONFLICT, "Set the first month of the season before starting it.");
        }
        LeagueService.parseMonth(current.getFirstMonth());
        rosters.storeDraftedRosters(leagueId);
        events.publishEvent(new MonthClosing(leagueId));
        current.setStatus(LeagueStatus.IN_SEASON);
        current.setCurrentMonth(0);
        for (RosterStock stock : scoredStocks(current, 0)) {
            PriceSnapshot start = snapshots.findByLeagueIdAndStockIdAndMonthIndex(leagueId, stock.stockId(), -1)
                    .orElseGet(() -> new PriceSnapshot(leagueId, stock.stockId(), stock.ticker(), -1, null));
            DailyPrice price = latest.get(stock.stockId());
            if (start.effective() == null && price != null) {
                start.setApiClose(price.getClosePrice());
            }
            snapshots.save(start);
        }
        calls.lockMonth(leagueId, 0);
        league.log(leagueId, "SEASON", "Season started. " + CallService.label(current, 0) + " is live.");
    }

    // Closes the live month: stores each roster stock's month-end price, scores it, and opens the next
    // month. A stock joining a roster next month needs that price too: it is where its month starts.
    @Transactional
    public void finalizeMonth(int leagueId) {
        int asked = league.league(leagueId).getCurrentMonth();
        League current = rosters.lock(leagueId);
        LeagueService.requireStatus(current, LeagueStatus.IN_SEASON, "No month is live.");
        int month = current.getCurrentMonth();
        if (month != asked) {
            // Someone else closed the month while this request waited; closing again would skip one.
            throw new LeagueException(HttpStatus.CONFLICT, CallService.label(current, asked) + " has just been closed.");
        }
        events.publishEvent(new MonthClosing(leagueId));
        Map<Integer, DailyPrice> latest = latestByStockId();
        List<String> missing = new ArrayList<>();
        for (RosterStock stock : scoredStocks(current, month)) {
            PriceSnapshot snap = snapshots.findByLeagueIdAndStockIdAndMonthIndex(leagueId, stock.stockId(), month)
                    .orElseGet(() -> new PriceSnapshot(leagueId, stock.stockId(), stock.ticker(), month, null));
            if (snap.effective() == null) {
                DailyPrice price = latest.get(stock.stockId());
                if (price == null) {
                    missing.add(stock.ticker());
                    continue;
                }
                snap.setApiClose(price.getClosePrice());
            }
            snapshots.save(snap);
        }
        if (!missing.isEmpty()) {
            throw new LeagueException(HttpStatus.CONFLICT, "No closing price yet for " + String.join(", ", missing)
                    + ". Refresh prices or enter them by hand, then finalize again.");
        }
        int next = month + 1;
        boolean seasonOver = next >= current.getSeasonMonths();
        if (seasonOver) {
            current.setStatus(LeagueStatus.COMPLETE);
            league.log(leagueId, "SCORE", CallService.label(current, month) + " is final. The season is complete.");
        } else {
            current.setCurrentMonth(next);
            calls.lockMonth(leagueId, next);
            league.log(leagueId, "SCORE", CallService.label(current, month) + " is final. "
                    + CallService.label(current, next) + " is live.");
        }
        notifyMonthScored(current, month, seasonOver ? null : CallService.label(current, next));
        if (seasonOver) {
            awardTrophy(current);
        }
    }

    // Gives the league's trophy to the owner of the first-place team, replacing any earlier award
    // (a price corrected after the season can change the winner). A bot in first place takes no trophy.
    private void awardTrophy(League current) {
        int leagueId = current.getId();
        Optional<Trophy> before = trophies.findByLeagueId(leagueId);
        List<StandingRow> table = standings(leagueId);
        Team winner = table.isEmpty() ? null : teams.findById(table.get(0).teamId()).orElse(null);
        boolean human = winner != null && !winner.isBot() && winner.getOwnerEmail() != null;
        boolean sameOwner = human && before.isPresent()
                && before.get().getOwnerEmail().equalsIgnoreCase(winner.getOwnerEmail());
        before.ifPresent(old -> {
            trophies.delete(old);
            trophies.flush();
        });
        if (!human) {
            league.log(leagueId, "TROPHY", winner == null ? "No team finished the season, so no trophy is awarded."
                    : winner.getName() + " (bot) won the league, so no trophy is awarded.");
            return;
        }
        double points = table.get(0).total();
        trophies.save(new Trophy(leagueId, current.getName(), winner.getName(), winner.getOwnerEmail(), points,
                current.getSeasonMonths(), sameOwner ? before.get().getAwardedAt() : clock.instant()));
        if (!sameOwner) {
            league.log(leagueId, "TROPHY", winner.getName() + " won the league with " + String.format("%+.1f", points) + " points");
            notifications.leagueWon(current.getName(), winner, points);
        }
    }

    // Closes the live month by itself once it has ended and every stock it needs has a recent price.
    // Returns false (and changes nothing) while prices are missing or stale, so the next run tries again.
    @Transactional
    public boolean finalizeIfDue(int leagueId, LocalDate today) {
        League current = rosters.lock(leagueId);
        if (current.getStatus() != LeagueStatus.IN_SEASON) {
            return false;
        }
        YearMonth live = LeagueService.parseMonth(current.getFirstMonth()).plusMonths(current.getCurrentMonth());
        if (!YearMonth.from(today).isAfter(live)) {
            return false;
        }
        LocalDate fresh = live.atEndOfMonth().minusDays(3);
        Map<Integer, DailyPrice> latest = latestByStockId();
        for (RosterStock stock : scoredStocks(current, current.getCurrentMonth())) {
            DailyPrice price = latest.get(stock.stockId());
            if (price == null || price.getTradeDate().isBefore(fresh)) {
                log.warn("{}: month not closed automatically: {} has no current price yet", current.getName(), stock.ticker());
                return false;
            }
        }
        finalizeMonth(leagueId);
        return true;
    }

    // Each player's calls for the live month, priced from the latest close against the month's start.
    public List<LiveRow> liveBreakdown(int leagueId, long teamId) {
        League current = league.league(leagueId);
        if (current.getStatus() != LeagueStatus.IN_SEASON) {
            return List.of();
        }
        int month = current.getCurrentMonth();
        return liveRows(named(rosters.rosters(leagueId).teamAt(teamId, month)), callPicks.findByTeamIdAndMonthIndex(teamId, month),
                month, snapshotIndex(leagueId), latestByStockId());
    }

    // The standings with the calls behind each team's live points, for the scoreboard. The calls are of a
    // month that has started, so they are no longer secret.
    public LiveBoard liveBoard(int leagueId) {
        Book book = book(leagueId);
        Map<Long, List<LiveRow>> calls = new HashMap<>();
        if (book.league().getStatus() == LeagueStatus.IN_SEASON) {
            int month = book.league().getCurrentMonth();
            Map<Integer, RosterStock> stocksById = new HashMap<>();
            named(book.held().at(month)).forEach(stock -> stocksById.put(stock.stockId(), stock));
            for (Team team : book.teams()) {
                List<RosterStock> roster = book.held().teamAt(team.getId(), month).stream()
                        .map(slot -> stocksById.get(slot.getStockId())).toList();
                calls.put(team.getId(), liveRows(roster, book.callsOf(team.getId(), month), month, book.snapshots(), book.live()));
            }
        }
        return new LiveBoard(standings(book), calls);
    }

    private static List<LiveRow> liveRows(List<RosterStock> roster, List<CallPick> picks, int month,
                                          Map<String, PriceSnapshot> index, Map<Integer, DailyPrice> live) {
        Map<String, RosterStock> byTicker = new HashMap<>();
        for (RosterStock stock : roster) {
            byTicker.put(stock.ticker(), stock);
        }
        List<LiveRow> rows = new ArrayList<>();
        for (CallPick pick : picks) {
            RosterStock stock = byTicker.get(pick.getTicker());
            if (stock == null) {
                continue;
            }
            PriceSnapshot start = index.get(key(stock.stockId(), month - 1));
            BigDecimal startPrice = start == null ? null : start.effective();
            DailyPrice latestPrice = live.get(stock.stockId());
            BigDecimal livePrice = latestPrice == null ? null : latestPrice.getClosePrice();
            double ret = 0;
            double points = 0;
            if (startPrice != null && livePrice != null && startPrice.signum() != 0) {
                ret = livePrice.doubleValue() / startPrice.doubleValue() - 1;
                points = Scoring.points(ret, pick.getDirection(), pick.isLevered());
            }
            rows.add(new LiveRow(stock.ticker(), stock.name(), pick.getDirection(), pick.isLevered(),
                    startPrice, livePrice, ret * 100, points));
        }
        rows.sort(Comparator.comparing(LiveRow::ticker));
        return rows;
    }

    private void notifyMonthScored(League current, int month, String nextLabel) {
        Map<Long, StandingRow> rows = new HashMap<>();
        for (StandingRow row : standings(current.getId())) {
            rows.put(row.teamId(), row);
        }
        for (Team team : league.seatedTeams(current.getId())) {
            StandingRow row = rows.get(team.getId());
            if (!team.isBot() && row != null) {
                notifications.monthScored(current.getName(), team, CallService.label(current, month),
                        row.monthly().get(month), row.rank(), rows.size(), nextLabel);
            }
        }
    }

    // Enters an admin's correction for a roster stock's price in a month that has started.
    @Transactional
    public void overridePrice(int leagueId, String ticker, int month, BigDecimal close) {
        League current = league.league(leagueId);
        if (current.getStatus() != LeagueStatus.IN_SEASON && current.getStatus() != LeagueStatus.COMPLETE) {
            throw new LeagueException(HttpStatus.CONFLICT, "Prices can be corrected once the season has started.");
        }
        int lastMonth = current.getStatus() == LeagueStatus.COMPLETE ? current.getSeasonMonths() - 1 : current.getCurrentMonth();
        if (month < -1 || month > lastMonth) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "That month has not started yet.");
        }
        if (close == null || close.signum() <= 0) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "The price must be a positive number.");
        }
        RosterStock stock = rosterStock(leagueId, ticker);
        PriceSnapshot snap = snapshots.findByLeagueIdAndStockIdAndMonthIndex(leagueId, stock.stockId(), month)
                .orElseGet(() -> new PriceSnapshot(leagueId, stock.stockId(), stock.ticker(), month, null));
        snap.setManualClose(close.setScale(4, RoundingMode.HALF_UP));
        snapshots.saveAndFlush(snap);
        league.log(leagueId, "OVERRIDE", stock.ticker() + " " + CallService.label(current, month) + " close set by hand to $" + close.setScale(2, RoundingMode.HALF_UP));
        rescoreTrophyIfComplete(current);
    }

    @Transactional
    public void clearOverride(int leagueId, String ticker, int month) {
        League current = league.league(leagueId);
        RosterStock stock = rosterStock(leagueId, ticker);
        PriceSnapshot snap = snapshots.findByLeagueIdAndStockIdAndMonthIndex(leagueId, stock.stockId(), month)
                .orElseThrow(() -> new LeagueException(HttpStatus.NOT_FOUND, "There is no price to clear for " + stock.ticker() + "."));
        if (!snap.isManual()) {
            throw new LeagueException(HttpStatus.CONFLICT, stock.ticker() + " has no price set by hand for that month.");
        }
        snap.setManualClose(null);
        snapshots.saveAndFlush(snap);
        league.log(leagueId, "OVERRIDE", stock.ticker() + " " + CallService.label(current, month) + " reverted to the price feed");
        rescoreTrophyIfComplete(current);
    }

    private void rescoreTrophyIfComplete(League current) {
        if (current.getStatus() == LeagueStatus.COMPLETE) {
            awardTrophy(current);
        }
    }

    public int finalizedMonths(League current) {
        return switch (current.getStatus()) {
            case COMPLETE -> current.getSeasonMonths();
            case IN_SEASON -> current.getCurrentMonth();
            default -> 0;
        };
    }

    public List<StandingRow> standings(int leagueId) {
        return standings(book(leagueId));
    }

    // Loads the rosters, calls and prices once for the whole league (five queries), rather than per
    // team and month.
    private Book book(int leagueId) {
        League current = league.league(leagueId);
        List<Team> seated = league.seatedTeams(leagueId);
        boolean inSeason = current.getStatus() == LeagueStatus.IN_SEASON;
        return new Book(current, seated, rosters.rosters(leagueId), callPicksByTeamAndMonth(seated),
                snapshotIndex(leagueId), inSeason ? latestByStockId() : Map.of());
    }

    private List<StandingRow> standings(Book book) {
        int finalized = finalizedMonths(book.league());
        boolean inSeason = book.league().getStatus() == LeagueStatus.IN_SEASON;
        List<StandingRow> rows = new ArrayList<>();
        for (Team team : book.teams()) {
            long id = team.getId();
            List<Double> monthly = new ArrayList<>();
            for (int m = 0; m < finalized; m++) {
                monthly.add(points(book.held().stockIdsAt(id, m), book.callsOf(id, m), m, book.snapshots(), null));
            }
            Double liveTotal = null;
            if (inSeason) {
                int month = book.league().getCurrentMonth();
                liveTotal = points(book.held().stockIdsAt(id, month), book.callsOf(id, month), month, book.snapshots(), book.live());
            }
            rows.add(row(team, monthly, liveTotal));
        }
        rows.sort(TABLE_ORDER);
        Map<Long, Integer> before = finalized < 2 ? Map.of() : ranksWithoutLastMonth(book.teams(), rows);
        List<StandingRow> ranked = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            StandingRow r = rows.get(i);
            ranked.add(new StandingRow(i + 1, r.teamId(), r.name(), r.color(), r.bot(), r.monthly(), r.live(), r.total(),
                    r.best(), before.get(r.teamId()), r.lastMonthPoints(), r.bestMonth()));
        }
        return ranked;
    }

    private static StandingRow row(Team team, List<Double> monthly, Double live) {
        double total = 0;
        Integer bestMonth = null;
        for (int m = 0; m < monthly.size(); m++) {
            total += monthly.get(m);
            if (bestMonth == null || monthly.get(m) > monthly.get(bestMonth)) {
                bestMonth = m;
            }
        }
        return new StandingRow(0, team.getId(), team.getName(), team.getColor(), team.isBot(), monthly, live, total,
                bestMonth == null ? 0 : monthly.get(bestMonth), null,
                monthly.isEmpty() ? null : monthly.get(monthly.size() - 1), bestMonth);
    }

    // Each team's rank as the table stood one finished month ago.
    private static Map<Long, Integer> ranksWithoutLastMonth(List<Team> teams, List<StandingRow> rows) {
        Map<Long, Team> byId = new HashMap<>();
        teams.forEach(team -> byId.put(team.getId(), team));
        List<StandingRow> earlier = new ArrayList<>(rows.stream()
                .map(r -> row(byId.get(r.teamId()), r.monthly().subList(0, r.monthly().size() - 1), null)).toList());
        earlier.sort(TABLE_ORDER);
        Map<Long, Integer> ranks = new HashMap<>();
        for (int i = 0; i < earlier.size(); i++) {
            ranks.put(earlier.get(i).teamId(), i + 1);
        }
        return ranks;
    }

    // The price table for the admin: every stock that has been on a roster, its starting price and month-end prices.
    public List<PriceRow> priceTable(int leagueId) {
        League current = league.league(leagueId);
        Map<String, PriceSnapshot> index = snapshotIndex(leagueId);
        Map<Integer, DailyPrice> live = latestByStockId();
        List<PriceRow> rows = new ArrayList<>();
        for (RosterStock stock : rosterStocks(leagueId)) {
            Map<Integer, PriceCell> cells = new LinkedHashMap<>();
            for (int m = -1; m < current.getSeasonMonths(); m++) {
                PriceSnapshot snap = index.get(key(stock.stockId(), m));
                if (snap != null) {
                    cells.put(m, new PriceCell(snap.effective(), snap.isManual()));
                }
            }
            DailyPrice latest = live.get(stock.stockId());
            rows.add(new PriceRow(stock.ticker(), stock.name(), latest == null ? null : latest.getClosePrice(), cells));
        }
        return rows;
    }

    // Stocks the live or next month needs that have no price from the feed yet.
    public List<String> missingPrices(int leagueId) {
        League current = league.league(leagueId);
        Map<Integer, DailyPrice> latest = latestByStockId();
        return scoredStocks(current, RosterService.liveMonth(current)).stream().filter(s -> !latest.containsKey(s.stockId())).map(RosterStock::ticker).toList();
    }

    public record PriceCell(BigDecimal price, boolean manual) {
    }

    public record PriceRow(String ticker, String name, BigDecimal livePrice, Map<Integer, PriceCell> months) {
    }

    // Points a team scored in month m from its calls that month: finished months use the month-end
    // prices; the live month (when livePrices is given) uses today's price against the start of the
    // month. roster maps the tickers the team held that month to their stock ids.
    private double points(Map<String, Integer> roster, List<CallPick> monthCalls, int month,
                          Map<String, PriceSnapshot> snapshotIndex, Map<Integer, DailyPrice> livePrices) {
        double total = 0;
        for (CallPick pick : monthCalls) {
            Integer stockId = roster.get(pick.getTicker());
            if (stockId == null) {
                continue;
            }
            PriceSnapshot start = snapshotIndex.get(key(stockId, month - 1));
            BigDecimal startPrice = start == null ? null : start.effective();
            BigDecimal endPrice;
            if (livePrices != null) {
                DailyPrice live = livePrices.get(stockId);
                endPrice = live == null ? null : live.getClosePrice();
            } else {
                PriceSnapshot end = snapshotIndex.get(key(stockId, month));
                endPrice = end == null ? null : end.effective();
            }
            if (startPrice == null || endPrice == null || startPrice.signum() == 0) {
                continue;
            }
            double ret = endPrice.doubleValue() / startPrice.doubleValue() - 1;
            total += Scoring.points(ret, pick.getDirection(), pick.isLevered());
        }
        return total;
    }

    // Every call of these teams, by team and month. Ticker order fixes the order points are added in,
    // so a score cannot change in its last decimal place from one request to the next.
    private Map<Long, Map<Integer, List<CallPick>>> callPicksByTeamAndMonth(List<Team> teams) {
        Map<Long, Map<Integer, List<CallPick>>> calls = new HashMap<>();
        if (teams.isEmpty()) {
            return calls;
        }
        for (CallPick pick : callPicks.findByTeamIdInOrderByTickerAsc(teams.stream().map(Team::getId).toList())) {
            calls.computeIfAbsent(pick.getTeamId(), team -> new HashMap<>())
                    .computeIfAbsent(pick.getMonthIndex(), month -> new ArrayList<>())
                    .add(pick);
        }
        return calls;
    }

    private Map<String, PriceSnapshot> snapshotIndex(int leagueId) {
        Map<String, PriceSnapshot> index = new HashMap<>();
        for (PriceSnapshot snap : snapshots.findByLeagueId(leagueId)) {
            index.put(key(snap.getStockId(), snap.getMonthIndex()), snap);
        }
        return index;
    }

    private static String key(int stockId, int month) {
        return stockId + "|" + month;
    }

    private Map<Integer, DailyPrice> latestByStockId() {
        Map<Integer, DailyPrice> out = new HashMap<>();
        for (DailyPrice price : prices.findLatestForEachStock()) {
            out.put(price.getStockId(), price);
        }
        return out;
    }

    public record RosterStock(int stockId, String ticker, String name) {
    }

    // Every stock that has been on a roster in the league, once each.
    private List<RosterStock> rosterStocks(int leagueId) {
        return named(rosters.rosters(leagueId).all());
    }

    // The stocks whose price at the end of this month matters: those on a roster during it, and those
    // joining one for the month after, which start from that price.
    private List<RosterStock> scoredStocks(League current, int month) {
        LeagueRosters held = rosters.rosters(current.getId());
        List<RosterSlot> slots = new ArrayList<>(held.at(month));
        if (month + 1 < current.getSeasonMonths()) {
            slots.addAll(held.at(month + 1));
        }
        return named(slots);
    }

    private List<RosterStock> named(List<RosterSlot> slots) {
        Map<Integer, RosterStock> out = new LinkedHashMap<>();
        Map<Integer, String> names = namesById();
        for (RosterSlot slot : slots) {
            out.putIfAbsent(slot.getStockId(), new RosterStock(slot.getStockId(), slot.getTicker(),
                    names.getOrDefault(slot.getStockId(), slot.getTicker())));
        }
        return new ArrayList<>(out.values());
    }

    private Map<Integer, String> namesById() {
        Map<Integer, String> out = new HashMap<>();
        for (Stock stock : stocks.findAll()) {
            out.put(stock.getId(), stock.getName());
        }
        return out;
    }

    private RosterStock rosterStock(int leagueId, String ticker) {
        String wanted = ticker == null ? "" : ticker.trim();
        return rosterStocks(leagueId).stream()
                .filter(s -> s.ticker().equalsIgnoreCase(wanted))
                .findFirst()
                .orElseThrow(() -> new LeagueException(HttpStatus.BAD_REQUEST, wanted + " is not on a roster, so it is not scored."));
    }
}
