package com.alphadraft.skeleton.league.insights;

import com.alphadraft.skeleton.league.CallPick;
import com.alphadraft.skeleton.league.CallPickRepository;
import com.alphadraft.skeleton.league.CallService;
import com.alphadraft.skeleton.league.DraftPickRepository;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueAccess;
import com.alphadraft.skeleton.league.LeagueException;
import com.alphadraft.skeleton.league.LeagueRosters;
import com.alphadraft.skeleton.league.LeagueService;
import com.alphadraft.skeleton.league.PriceSnapshot;
import com.alphadraft.skeleton.league.PriceSnapshotRepository;
import com.alphadraft.skeleton.league.RosterService;
import com.alphadraft.skeleton.league.Scoring;
import com.alphadraft.skeleton.league.SeasonService;
import com.alphadraft.skeleton.league.Team;
import com.alphadraft.skeleton.league.TeamStatus;
import com.alphadraft.skeleton.league.insights.LeagueHistory.Call;
import com.alphadraft.skeleton.league.insights.LeagueHistory.Drafted;
import com.alphadraft.skeleton.league.insights.LeagueHistory.Member;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.StockRepository;
import com.alphadraft.skeleton.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The monthly recap and the power rankings, for a league's members and whoever runs it. Everything is
// worked out from the stored calls, rosters and prices on each request; nothing is written. Months are
// 0-based, as in the rest of the API.
@Service
@Transactional(readOnly = true)
public class LeagueInsightsService {

    // One issue in the recap list. winners has every team that shared the top score. scoredAt is null
    // when the league's log does not say.
    public record Issue(int month, String label, Instant scoredAt, List<Member> winners, double points) {
    }

    // seasonMonths is the length of the season; teams has everyone the other parts refer to by id.
    public record RecapView(int month, String label, int seasonMonths, Instant scoredAt, Long myTeamId, List<Member> teams,
                            List<Recap.Headline> headlines, List<Recap.TeamMonth> table, List<Call> best, List<Call> worst,
                            List<Recap.Award> awards, Recap.Market market, Recap.Matchup matchup, Recap.DraftWatch draft) {
    }

    public record MonthName(int month, String label) {
    }

    // month and label are null, and the lists empty, until the first month is scored. market is null
    // when the closes to work it out are missing.
    public record RankingsView(Integer month, String label, List<MonthName> months, Long myTeamId,
                               List<PowerRankings.Row> rows, PowerRankings.Benchmark market) {
    }

    private final LeagueService league;
    private final SeasonService season;
    private final RosterService rosters;
    private final CallPickRepository callPicks;
    private final PriceSnapshotRepository snapshots;
    private final DraftPickRepository draftPicks;
    private final StockRepository stocks;
    private final UserRepository users;
    private final MarketBenchmark market;
    private final InsightQueries queries;

    LeagueInsightsService(LeagueService league, SeasonService season, RosterService rosters, CallPickRepository callPicks,
                          PriceSnapshotRepository snapshots, DraftPickRepository draftPicks, StockRepository stocks,
                          UserRepository users, MarketBenchmark market, InsightQueries queries) {
        this.league = league;
        this.season = season;
        this.rosters = rosters;
        this.callPicks = callPicks;
        this.snapshots = snapshots;
        this.draftPicks = draftPicks;
        this.stocks = stocks;
        this.users = users;
        this.market = market;
        this.queries = queries;
    }

    // Every scored month, newest first.
    public List<Issue> issues(int leagueId, Authentication caller) {
        LeagueHistory history = history(require(leagueId, caller).league());
        List<Instant> times = scoredAt(leagueId, history.scored());
        List<Issue> out = new ArrayList<>();
        for (int month = history.scored() - 1; month >= 0; month--) {
            Map<Long, Double> scores = history.points().get(month);
            double top = scores.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
            out.add(new Issue(month, history.labels().get(month), times.get(month), history.teams().stream()
                    .filter(team -> top - scores.get(team.id()) < AllPlay.SAME).toList(), top));
        }
        return out;
    }

    public RecapView recap(int leagueId, int month, Authentication caller) {
        Viewer viewer = require(leagueId, caller);
        LeagueHistory history = history(viewer.league());
        requireScored(history, month);
        // Every scored month at once: one read of the prices then serves the whole season.
        Recap recap = Recap.of(history, month, marketPoints(viewer.league(), history.scored()).get(month));
        return new RecapView(month, history.labels().get(month), history.labels().size(),
                scoredAt(leagueId, history.scored()).get(month), viewer.teamId(), history.teams(), recap.headlines(),
                recap.table(), recap.best(), recap.worst(), recap.awards(), recap.market(), recap.matchup(), recap.draft());
    }

    // month is the last month to count; without one, the latest scored month.
    public RankingsView rankings(int leagueId, Integer month, Authentication caller) {
        Viewer viewer = require(leagueId, caller);
        LeagueHistory history = history(viewer.league());
        if (month == null && history.scored() == 0) {
            return new RankingsView(null, null, List.of(), viewer.teamId(), List.of(), null);
        }
        int shown = month == null ? history.scored() - 1 : month;
        requireScored(history, shown);
        List<Double> benchmark = marketPoints(viewer.league(), history.scored());
        List<PowerRankings.Row> rows = PowerRankings.of(history, shown, benchmark);
        List<MonthName> months = new ArrayList<>();
        for (int m = 0; m < history.scored(); m++) {
            months.add(new MonthName(m, history.labels().get(m)));
        }
        return new RankingsView(shown, history.labels().get(shown), months, viewer.teamId(), rows,
                PowerRankings.benchmark(history, shown, benchmark, rows));
    }

    private record Viewer(League league, Long teamId) {
    }

    private Viewer require(int leagueId, Authentication caller) {
        League current = league.league(leagueId);
        Long teamId = league.teamOf(leagueId, caller.getName())
                .filter(team -> team.getStatus() == TeamStatus.ACCEPTED).map(Team::getId).orElse(null);
        if (teamId == null && !LeagueAccess.canManage(current, caller)) {
            throw new LeagueException(HttpStatus.FORBIDDEN, "Only league members can read the recap and the power rankings.");
        }
        return new Viewer(current, teamId);
    }

    private static void requireScored(LeagueHistory history, int month) {
        if (month < 0 || month >= history.labels().size()) {
            throw new LeagueException(HttpStatus.NOT_FOUND, "There is no such month in this season.");
        }
        if (month >= history.scored()) {
            throw new LeagueException(HttpStatus.NOT_FOUND, history.labels().get(month) + " has not been scored yet.");
        }
    }

    private List<Double> marketPoints(League current, int months) {
        return current.getFirstMonth() == null ? Collections.nCopies(months, null)
                : market.points(LeagueService.parseMonth(current.getFirstMonth()), months);
    }

    // When each month was scored, from the log. All unknown if the log does not have one line a month.
    private List<Instant> scoredAt(int leagueId, int scored) {
        List<Instant> times = queries.scoredAt(leagueId);
        return times.size() == scored ? times : Collections.nCopies(scored, null);
    }

    // Scores every call the way SeasonService.standings does: with the month-end prices the league
    // stored, and only for stocks the team held that month.
    LeagueHistory history(League current) {
        int leagueId = current.getId();
        int scored = season.finalizedMonths(current);
        List<String> labels = CallService.labels(current);
        List<Team> seated = league.seatedTeams(leagueId);
        if (scored == 0 || seated.isEmpty()) {
            return new LeagueHistory(List.of(), labels, List.of(), List.of(), List.of());
        }
        Map<Integer, String> names = new HashMap<>();
        stocks.findAll().forEach(stock -> names.put(stock.getId(), stock.getName()));
        Map<String, BigDecimal> closes = new HashMap<>();
        for (PriceSnapshot snap : snapshots.findByLeagueId(leagueId)) {
            closes.put(key(snap.getStockId(), snap.getMonthIndex()), snap.effective());
        }
        LeagueRosters held = rosters.rosters(leagueId);
        Map<String, Map<String, Integer>> rosterOf = new HashMap<>();
        List<List<Call>> calls = new ArrayList<>();
        List<Map<Long, Double>> points = new ArrayList<>();
        for (int m = 0; m < scored; m++) {
            Map<Long, Double> scores = new HashMap<>();
            for (Team team : seated) {
                scores.put(team.getId(), 0.0);
                rosterOf.put(key(team.getId(), m), held.stockIdsAt(team.getId(), m));
            }
            points.add(scores);
            calls.add(new ArrayList<>());
        }
        for (CallPick pick : callPicks.findByTeamIdInOrderByTickerAsc(seated.stream().map(Team::getId).toList())) {
            int month = pick.getMonthIndex();
            Integer stockId = month >= scored ? null : rosterOf.get(key(pick.getTeamId(), month)).get(pick.getTicker());
            BigDecimal start = stockId == null ? null : closes.get(key(stockId, month - 1));
            BigDecimal end = stockId == null ? null : closes.get(key(stockId, month));
            if (start == null || end == null || start.signum() == 0) {
                continue;
            }
            double change = end.doubleValue() / start.doubleValue() - 1;
            double made = Scoring.points(change, pick.getDirection(), pick.isLevered());
            calls.get(month).add(new Call(pick.getTeamId(), pick.getTicker(), names.getOrDefault(stockId, ""),
                    pick.getDirection(), pick.isLevered(), change * 100, made));
            points.get(month).merge(pick.getTeamId(), made, Double::sum);
        }
        List<Drafted> drafted = draftPicks.findByLeagueIdOrderByOverallAsc(leagueId).stream()
                .filter(pick -> pick.getStockId() != null)
                .map(pick -> new Drafted(pick.getTeamId(), pick.getTicker(), names.getOrDefault(pick.getStockId(), ""),
                        pick.getRound(), pick.getOverall()))
                .toList();
        return new LeagueHistory(members(seated), labels, points, calls, drafted);
    }

    private static String key(long id, int month) {
        return id + "|" + month;
    }

    private List<Member> members(List<Team> seated) {
        Map<String, User> owners = new HashMap<>();
        List<String> emails = seated.stream().map(Team::getOwnerEmail).filter(Objects::nonNull).toList();
        if (!emails.isEmpty()) {
            users.findByEmailIn(emails).forEach(user -> owners.put(user.getEmail(), user));
        }
        return seated.stream().map(team -> {
            User owner = team.getOwnerEmail() == null ? null : owners.get(team.getOwnerEmail());
            return new Member(team.getId(), team.getName(), team.getColor(), team.isBot(),
                    owner == null ? null : owner.getId(), owner == null ? null : owner.publicName());
        }).toList();
    }
}
