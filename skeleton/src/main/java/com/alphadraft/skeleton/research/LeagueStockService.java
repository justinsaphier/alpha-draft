package com.alphadraft.skeleton.research;

import com.alphadraft.skeleton.league.CallPick;
import com.alphadraft.skeleton.league.CallPickRepository;
import com.alphadraft.skeleton.league.CallService;
import com.alphadraft.skeleton.league.DraftPick;
import com.alphadraft.skeleton.league.DraftPickRepository;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueService;
import com.alphadraft.skeleton.league.LeagueStatus;
import com.alphadraft.skeleton.league.PriceSnapshot;
import com.alphadraft.skeleton.league.PriceSnapshotRepository;
import com.alphadraft.skeleton.league.RosterService;
import com.alphadraft.skeleton.league.RosterSpots;
import com.alphadraft.skeleton.league.Scoring;
import com.alphadraft.skeleton.league.Team;
import com.alphadraft.skeleton.league.TeamStatus;
import com.alphadraft.skeleton.model.Stock;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

// One stock as one league sees it: who has it, where it was drafted, and how it did in each month of
// the season, with the calls made on it. Only the league's members see this.
@Service
public class LeagueStockService {

    public record Owner(long teamId, String name, String color, boolean bot, boolean mine) {
    }

    // pick is the overall pick number.
    public record Drafted(int round, int pick, long teamId, String teamName) {
    }

    // Who has the stock. owner is null while it is available. spot is the roster spot its sector fills.
    // canAdd is true when the viewer's team could pick it up now.
    public record Ownership(int leagueId, boolean available, Owner owner, Drafted drafted, String spot, boolean canAdd) {
    }

    // What the stock's owner that month called. points follow the league's scoring.
    public record Call(long teamId, String teamName, String teamColor, String direction, boolean levered, Double points) {
    }

    // state is FINAL or LIVE. For the live month, endPrice is the latest close, returnPct (a percentage)
    // and points are measured to it, and startPrice lets the page carry on with live prices.
    public record Month(int month, String label, String state, BigDecimal startPrice, BigDecimal endPrice,
                        Double returnPct, Call call) {
    }

    public record LeagueStock(String ticker, String name, String sector, LeagueStatus leagueStatus, Ownership ownership,
                              List<Month> months) {
    }

    static final String FINAL = "FINAL";
    static final String LIVE = "LIVE";

    private final LeagueService leagues;
    private final DraftPickRepository draftPicks;
    private final CallPickRepository callPicks;
    private final PriceSnapshotRepository snapshots;
    private final ResearchCloseQueries closes;
    private final StockFinder stocks;
    private final RosterService rosters;

    public LeagueStockService(LeagueService leagues, DraftPickRepository draftPicks, CallPickRepository callPicks,
                              PriceSnapshotRepository snapshots, ResearchCloseQueries closes, StockFinder stocks,
                              RosterService rosters) {
        this.leagues = leagues;
        this.draftPicks = draftPicks;
        this.callPicks = callPicks;
        this.snapshots = snapshots;
        this.closes = closes;
        this.stocks = stocks;
        this.rosters = rosters;
    }

    public LeagueStock stockInLeague(int leagueId, String ticker, String viewerEmail, boolean siteAdmin) {
        League league = leagues.league(leagueId);
        Optional<Team> viewer = memberTeam(leagueId, viewerEmail);
        if (viewer.isEmpty() && !siteAdmin) {
            throw new ResearchException(HttpStatus.FORBIDDEN, "Only members of this league can see who owns its stocks.");
        }
        Stock stock = stocks.byTicker(ticker);
        List<Team> teams = leagues.seatedTeams(leagueId);
        return new LeagueStock(stock.getTicker(), stock.getName(), stock.getSector(), league.getStatus(),
                ownership(league, stock, teams, viewer.orElse(null)), months(league, stock, teams));
    }

    // For the stock card: empty when the viewer is not in the league (the card then leaves this out).
    public Optional<Ownership> ownershipFor(int leagueId, Stock stock, String viewerEmail, boolean siteAdmin) {
        Optional<Team> viewer = memberTeam(leagueId, viewerEmail);
        if (viewer.isEmpty() && !siteAdmin) {
            return Optional.empty();
        }
        return Optional.of(ownership(leagues.league(leagueId), stock, leagues.seatedTeams(leagueId), viewer.orElse(null)));
    }

    private Optional<Team> memberTeam(int leagueId, String email) {
        return leagues.teamOf(leagueId, email).filter(team -> team.getStatus() == TeamStatus.ACCEPTED);
    }

    private Ownership ownership(League league, Stock stock, List<Team> teams, Team viewer) {
        DraftPick pick = draftPicks.findByLeagueIdOrderByOverallAsc(league.getId()).stream()
                .filter(p -> p.getStockId() != null && p.getStockId() == stock.getId())
                .findFirst().orElse(null);
        Team drafter = pick == null ? null : byId(teams, pick.getTeamId());
        Drafted drafted = drafter == null ? null
                : new Drafted(pick.getRound(), pick.getOverall(), drafter.getId(), drafter.getName());
        Team holder = ownerNow(league, stock, teams);
        Owner owner = holder == null ? null : new Owner(holder.getId(), holder.getName(), holder.getColor(), holder.isBot(),
                viewer != null && viewer.getId() == holder.getId());
        boolean rostersOpen = league.getStatus() == LeagueStatus.PRESEASON || league.getStatus() == LeagueStatus.IN_SEASON;
        return new Ownership(league.getId(), owner == null, owner, drafted,
                RosterSpots.labelFor(RosterSpots.spotForSector(stock.getSector())),
                owner == null && rostersOpen && viewer != null);
    }

    // Who holds the stock today, after any trades and pickups; the same answer the stock pool gets.
    private Team ownerNow(League league, Stock stock, List<Team> teams) {
        return rosters.owned(league.getId()).stream()
                .filter(slot -> slot.getStockId() == stock.getId())
                .findFirst().map(slot -> byId(teams, slot.getTeamId())).orElse(null);
    }

    // Every month that has started. Month prices are the ones the league is scored on when it has them;
    // for a stock nobody drafted they come from the daily closes at the same dates.
    private List<Month> months(League league, Stock stock, List<Team> teams) {
        boolean complete = league.getStatus() == LeagueStatus.COMPLETE;
        if (!complete && league.getStatus() != LeagueStatus.IN_SEASON) {
            return List.of();
        }
        int lastMonth = complete ? league.getSeasonMonths() - 1 : league.getCurrentMonth();
        YearMonth first = LeagueService.parseMonth(league.getFirstMonth());
        Map<Integer, BigDecimal> scored = new HashMap<>();
        for (PriceSnapshot snapshot : snapshots.findByLeagueId(league.getId())) {
            if (snapshot.getStockId() == stock.getId() && snapshot.effective() != null) {
                scored.put(snapshot.getMonthIndex(), snapshot.effective());
            }
        }
        List<ClosePoint> daily = closes.findSince(stock.getId(), first.atDay(1).minusDays(Returns.MAX_GAP_DAYS));
        Map<Integer, CallPick> calls = lockedCalls(stock, teams, lastMonth);

        List<Month> out = new ArrayList<>();
        for (int month = 0; month <= lastMonth; month++) {
            boolean live = !complete && month == lastMonth;
            YearMonth calendar = first.plusMonths(month);
            BigDecimal start = scored.getOrDefault(month - 1, closeOn(daily, calendar.minusMonths(1).atEndOfMonth()));
            BigDecimal end = live ? latest(daily) : scored.getOrDefault(month, closeOn(daily, calendar.atEndOfMonth()));
            Double returnPct = start == null || end == null || start.signum() == 0 ? null
                    : (end.doubleValue() / start.doubleValue() - 1) * 100;
            out.add(new Month(month, CallService.label(league, month), live ? LIVE : FINAL, start, end, returnPct,
                    call(calls.get(month), teams, returnPct)));
        }
        return out;
    }

    // The call on this stock in each month up to the live one. Those months have locked, so by the same
    // rule as a team's call sheet everyone may see them; next month's calls are never included.
    private Map<Integer, CallPick> lockedCalls(Stock stock, List<Team> teams, int lastMonth) {
        Map<Integer, CallPick> calls = new HashMap<>();
        if (teams.isEmpty()) {
            return calls;
        }
        for (CallPick pick : callPicks.findByTeamIdInOrderByTickerAsc(teams.stream().map(Team::getId).toList())) {
            if (pick.getTicker().equals(stock.getTicker()) && pick.getMonthIndex() <= lastMonth) {
                calls.put(pick.getMonthIndex(), pick);
            }
        }
        return calls;
    }

    private static Call call(CallPick pick, List<Team> teams, Double returnPct) {
        Team team = pick == null ? null : byId(teams, pick.getTeamId());
        if (team == null) {
            return null;
        }
        Double points = returnPct == null ? null
                : Scoring.points(returnPct / 100, pick.getDirection(), pick.isLevered());
        return new Call(team.getId(), team.getName(), team.getColor(), pick.getDirection(), pick.isLevered(), points);
    }

    private static Team byId(List<Team> teams, long id) {
        return teams.stream().filter(team -> team.getId() == id).findFirst().orElse(null);
    }

    private static BigDecimal latest(List<ClosePoint> daily) {
        return daily.isEmpty() ? null : daily.get(daily.size() - 1).close();
    }

    // The last close on or before a day, unless the nearest one is too old to stand for it.
    private static BigDecimal closeOn(List<ClosePoint> daily, LocalDate day) {
        ClosePoint found = null;
        for (ClosePoint point : daily) {
            if (point.date().isAfter(day)) {
                break;
            }
            found = point;
        }
        return found != null && Returns.reaches(found.date(), day) ? found.close() : null;
    }
}
