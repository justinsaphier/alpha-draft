package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.repository.StockRepository;
import com.alphadraft.skeleton.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// A team's page: who runs it, how it is doing, whom it holds in a month and which months' calls the
// viewer may open. Also the what-if report card for a month that has started.
@Service
@Transactional(readOnly = true)
public class TeamDetailService {

    // name is the owner's public name; their email is never sent.
    public record Owner(Long userId, String name) {
    }

    // One month of the season. points is null until the month starts. callsVisible says whether this
    // viewer may open the team's calls for it.
    public record MonthRow(int month, String label, Double points, boolean live, boolean finished,
                           boolean callsVisible) {
    }

    // How a stock came to the team.
    public enum Source { DRAFT, TRADE, PICKUP }

    // draftRound and draftOverall say where the stock went in the league's draft, whoever took it; null
    // when nobody did. sinceLabel is the first month a traded or picked-up stock counted.
    public record RosterRow(int spot, String spotLabel, String ticker, String name, String sector, BigDecimal price,
                            Integer draftRound, Integer draftOverall, Source source, String sinceLabel) {
    }

    // An agreed change of one spot that counts from a later month.
    public record Move(int month, String label, int spot, String spotLabel, String out, String outName, String in,
                       String inName) {
    }

    public record TeamDetail(long id, String name, String color, boolean bot, String status, boolean mine, Owner owner,
                             LeagueStatus leagueStatus, int currentMonth, Integer rank, int teamCount,
                             double seasonPoints, Double livePoints, List<MonthRow> months, int rosterMonth,
                             String rosterLabel, List<RosterRow> roster, List<Move> moves) {
    }

    // returnPct and points are null for a stock that could not be scored.
    public record WhatIfPick(String ticker, String name, String direction, boolean levered, BigDecimal startPrice,
                             BigDecimal endPrice, Double returnPct, Double points) {
    }

    // provisional is true while the month is live: the numbers then use the latest closes.
    public record WhatIfView(int month, String label, boolean provisional, List<WhatIfPick> picks, double actual,
                             double perfect, double allLong, double callSkill, WhatIf.Fix bestFix) {
    }

    private final LeagueService league;
    private final CallService calls;
    private final SeasonService season;
    private final RosterService rosters;
    private final DraftPickRepository draftPicks;
    private final LeagueTransactionRepository transactions;
    private final StockRepository stocks;
    private final DailyPriceRepository prices;
    private final UserRepository users;

    public TeamDetailService(LeagueService league, CallService calls, SeasonService season, RosterService rosters,
                             DraftPickRepository draftPicks, LeagueTransactionRepository transactions,
                             StockRepository stocks, DailyPriceRepository prices, UserRepository users) {
        this.league = league;
        this.calls = calls;
        this.season = season;
        this.rosters = rosters;
        this.draftPicks = draftPicks;
        this.transactions = transactions;
        this.stocks = stocks;
        this.prices = prices;
        this.users = users;
    }

    // month is the month to show the roster of; without one, the live month (or the first one before
    // the season). Rosters are public for every month, agreed moves included; calls are not.
    public TeamDetail detail(int leagueId, String viewerEmail, long teamId, Integer month) {
        League current = league.league(leagueId);
        List<Team> seated = league.seatedTeams(leagueId);
        Team team = seated.stream().filter(t -> t.getId() == teamId).findFirst()
                .orElseThrow(() -> new LeagueException(HttpStatus.NOT_FOUND, "This league has no such team."));
        int shown = month == null ? RosterService.liveMonth(current) : month;
        if (shown < 0 || shown >= current.getSeasonMonths()) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "There is no such month.");
        }
        boolean started = current.getStatus() == LeagueStatus.IN_SEASON || current.getStatus() == LeagueStatus.COMPLETE;
        SeasonService.StandingRow row = season.standings(leagueId).stream()
                .filter(r -> r.teamId() == teamId).findFirst().orElseThrow();
        Owner owner = team.getOwnerEmail() == null ? null : users.findByEmail(team.getOwnerEmail())
                .map(user -> new Owner(user.getId(), user.publicName())).orElse(null);
        Map<Integer, Stock> stockById = new HashMap<>();
        stocks.findAll().forEach(stock -> stockById.put(stock.getId(), stock));
        LeagueRosters held = rosters.rosters(leagueId);

        return new TeamDetail(team.getId(), team.getName(), team.getColor(), team.isBot(), team.getStatus().name(),
                CallService.isOwner(team, viewerEmail), owner, current.getStatus(), current.getCurrentMonth(),
                started ? row.rank() : null, seated.size(), row.total(), row.live(),
                months(current, team, viewerEmail, row), shown, CallService.label(current, shown),
                roster(current, team, held.teamAt(teamId, shown), stockById), moves(current, team, held, stockById));
    }

    // The report card for a month that has started, under the same rules as the calls themselves.
    public WhatIfView whatIf(int leagueId, String viewerEmail, long teamId, int month) {
        CallService.CallSheetView sheet = calls.viewFor(leagueId, viewerEmail, teamId, month);
        if (!sheet.locked()) {
            throw new LeagueException(HttpStatus.CONFLICT, sheet.label() + " has not started, so there is nothing to score yet.");
        }
        List<WhatIfPick> picks = new ArrayList<>();
        List<WhatIf.Called> scored = new ArrayList<>();
        for (CallService.CallRow row : sheet.picks()) {
            picks.add(new WhatIfPick(row.ticker(), row.name(), row.direction(), row.levered(), row.startPrice(),
                    sheet.finished() ? row.endPrice() : row.price(), row.returnPct(), row.points()));
            if (row.direction() != null && row.returnPct() != null) {
                scored.add(new WhatIf.Called(row.ticker(), row.direction(), row.levered(), row.returnPct()));
            }
        }
        WhatIf card = WhatIf.of(scored);
        return new WhatIfView(month, sheet.label(), !sheet.finished(), picks, card.actual(), card.perfect(),
                card.allLong(), card.callSkill(), card.bestFix());
    }

    private static List<MonthRow> months(League current, Team team, String viewerEmail, SeasonService.StandingRow row) {
        List<MonthRow> out = new ArrayList<>();
        for (int m = 0; m < current.getSeasonMonths(); m++) {
            boolean finished = m < row.monthly().size();
            boolean live = current.getStatus() == LeagueStatus.IN_SEASON && m == current.getCurrentMonth();
            out.add(new MonthRow(m, CallService.label(current, m), finished ? row.monthly().get(m) : live ? row.live() : null,
                    live, finished, CallService.canSee(current, team, viewerEmail, m)));
        }
        return out;
    }

    private List<RosterRow> roster(League current, Team team, List<RosterSlot> slots, Map<Integer, Stock> stockById) {
        if (slots.isEmpty()) {
            return List.of();
        }
        Map<Integer, DraftPick> drafted = new HashMap<>();
        for (DraftPick pick : draftPicks.findByLeagueIdOrderByOverallAsc(current.getId())) {
            if (pick.getStockId() != null) {
                drafted.put(pick.getStockId(), pick);
            }
        }
        Set<String> pickups = new HashSet<>();
        for (LeagueTransaction entry : transactions.findByLeagueIdAndTypeAndAtAfterOrderByAtAscIdAsc(current.getId(),
                LeagueTransaction.PICKUP, Instant.EPOCH)) {
            pickups.add(entry.getTeamId() + "|" + entry.getAddStockId() + "|" + entry.getEffectiveMonth());
        }
        Map<Integer, BigDecimal> latest = new HashMap<>();
        for (DailyPrice price : prices.findLatestForEachStock()) {
            latest.put(price.getStockId(), price.getClosePrice());
        }
        List<RosterRow> out = new ArrayList<>();
        for (RosterSlot slot : slots) {
            Stock stock = stockById.get(slot.getStockId());
            DraftPick pick = drafted.get(slot.getStockId());
            Source source;
            if (pickups.contains(team.getId() + "|" + slot.getStockId() + "|" + slot.getFromMonth())) {
                source = Source.PICKUP;
            } else if (slot.getFromMonth() == 0 && pick != null && pick.getTeamId() == team.getId()) {
                source = Source.DRAFT;
            } else {
                source = Source.TRADE;
            }
            out.add(new RosterRow(slot.getSpotId(), RosterSpots.labelFor(slot.getSpotId()), slot.getTicker(),
                    stock == null ? "" : stock.getName(), stock == null ? "" : stock.getSector(),
                    latest.get(slot.getStockId()), pick == null ? null : pick.getRound(),
                    pick == null ? null : pick.getOverall(), source,
                    source == Source.DRAFT ? null : CallService.label(current, slot.getFromMonth())));
        }
        return out;
    }

    // Changes agreed for months after the live one, soonest first.
    private static List<Move> moves(League current, Team team, LeagueRosters held, Map<Integer, Stock> stockById) {
        int live = RosterService.liveMonth(current);
        List<Move> out = new ArrayList<>();
        for (RosterSlot in : held.all()) {
            if (in.getTeamId() != team.getId() || in.getFromMonth() <= live) {
                continue;
            }
            held.teamAt(team.getId(), in.getFromMonth() - 1).stream()
                    .filter(slot -> slot.getSpotId() == in.getSpotId()).findFirst()
                    .ifPresent(before -> out.add(new Move(in.getFromMonth(), CallService.label(current, in.getFromMonth()),
                            in.getSpotId(), RosterSpots.labelFor(in.getSpotId()),
                            before.getTicker(), name(stockById, before), in.getTicker(), name(stockById, in))));
        }
        out.sort(Comparator.comparingInt(Move::month).thenComparingInt(Move::spot));
        return out;
    }

    private static String name(Map<Integer, Stock> stockById, RosterSlot slot) {
        Stock stock = stockById.get(slot.getStockId());
        return stock == null ? "" : stock.getName();
    }
}
