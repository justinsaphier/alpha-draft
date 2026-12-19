package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// This month's scores for a whole league, like a fantasy football scoreboard. The maths is
// SeasonService's; this arranges it by team and decides what may be shown.
@Service
public class ScoreboardService {

    // How a team's calls for the board's month got there. OPEN: the month has not locked and the team
    // has not sent calls yet.
    public enum CallsStatus { SUBMITTED, CARRIED_OVER, BOT, OPEN }

    // One call, with what the browser's livePoints() needs to price it again every second. livePrice is
    // the latest stored close, used until a live quote arrives.
    public record Position(String ticker, String name, String direction, boolean levered, BigDecimal startPrice,
                           BigDecimal livePrice) {
    }

    // rank is this month's place by monthPoints; seasonRank is the place by seasonPoints, which include
    // this month so far; startRank is the season rank the month began with (null in the first month).
    // positions is null unless the month is live and its calls have locked.
    public record TeamScore(long teamId, String name, String color, boolean bot, Long ownerId, Double monthPoints,
                            double seasonPoints, Integer rank, Integer seasonRank, Integer startRank,
                            CallsStatus calls, List<Position> positions) {
    }

    // month is the live month, the first month before the season, or the last one after it; null before
    // the draft is over. locked: its calls can no longer change and are open to everyone. locksAt: when
    // the calls that are open now will lock (next month's, or the first month's before the season); null
    // when none are.
    public record Scoreboard(int leagueId, LeagueStatus status, Integer month, String label, boolean locked, boolean live,
                             Instant locksAt, List<TeamScore> teams) {
    }

    private final LeagueService league;
    private final SeasonService season;
    private final CallSheetRepository sheets;
    private final UserRepository users;

    public ScoreboardService(LeagueService league, SeasonService season, CallSheetRepository sheets, UserRepository users) {
        this.league = league;
        this.season = season;
        this.sheets = sheets;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public Scoreboard of(int leagueId) {
        League current = league.league(leagueId);
        LeagueStatus status = current.getStatus();
        boolean live = status == LeagueStatus.IN_SEASON;
        Integer month = switch (status) {
            case PRESEASON -> 0;
            case IN_SEASON -> current.getCurrentMonth();
            case COMPLETE -> current.getSeasonMonths() - 1;
            default -> null;
        };
        SeasonService.LiveBoard board = season.liveBoard(leagueId);
        List<Team> seated = league.seatedTeams(leagueId);
        Map<Long, CallSheet> sheetOf = sheets(seated, month);
        Map<Long, Long> owners = owners(seated);
        int open = CallService.upcomingMonth(current);
        boolean locked = live || status == LeagueStatus.COMPLETE;

        List<TeamScore> teams = new ArrayList<>();
        for (SeasonService.StandingRow row : board.standings()) {
            Double points = live ? row.live() : row.lastMonthPoints();
            List<Position> positions = !live ? null : board.calls().getOrDefault(row.teamId(), List.of()).stream()
                    .map(call -> new Position(call.ticker(), call.name(), call.direction(), call.levered(),
                            call.startPrice(), call.livePrice())).toList();
            teams.add(new TeamScore(row.teamId(), row.name(), row.color(), row.bot(), owners.get(row.teamId()), points,
                    row.total() + (live && row.live() != null ? row.live() : 0), null, null, startRank(row, live),
                    month == null ? null : callsStatus(row.bot(), sheetOf.get(row.teamId()), locked), positions));
        }
        return new Scoreboard(leagueId, status, month, month == null ? null : CallService.label(current, month), locked, live,
                CallService.isOpen(current, open) ? MoveCalendar.locksAt(current, open) : null,
                locked ? ranked(teams) : teams);
    }

    // While a month is live the table still shows where everyone stood when it began.
    private static Integer startRank(SeasonService.StandingRow row, boolean live) {
        if (!live) {
            return row.previousRank();
        }
        return row.monthly().isEmpty() ? null : Integer.valueOf(row.rank());
    }

    // Ties keep the order of the standings, which the list arrives in.
    private static List<TeamScore> ranked(List<TeamScore> teams) {
        Map<Long, Integer> seasonRank = ranks(teams, Comparator.comparingDouble(TeamScore::seasonPoints).reversed());
        Comparator<TeamScore> byMonth = Comparator.comparingDouble((TeamScore t) -> t.monthPoints() == null ? 0 : t.monthPoints());
        Map<Long, Integer> monthRank = ranks(teams, byMonth.reversed());
        return teams.stream()
                .map(t -> new TeamScore(t.teamId(), t.name(), t.color(), t.bot(), t.ownerId(), t.monthPoints(), t.seasonPoints(),
                        monthRank.get(t.teamId()), seasonRank.get(t.teamId()), t.startRank(), t.calls(), t.positions()))
                .sorted(Comparator.comparingInt(TeamScore::rank)).toList();
    }

    private static Map<Long, Integer> ranks(List<TeamScore> teams, Comparator<TeamScore> order) {
        List<TeamScore> sorted = teams.stream().sorted(order).toList();
        Map<Long, Integer> out = new HashMap<>();
        for (int i = 0; i < sorted.size(); i++) {
            out.put(sorted.get(i).teamId(), i + 1);
        }
        return out;
    }

    // A locked sheet keeps the note of how it was filled in (CallService.lockMonth).
    private static CallsStatus callsStatus(boolean bot, CallSheet sheet, boolean locked) {
        if (bot) {
            return CallsStatus.BOT;
        }
        boolean submitted = sheet != null && sheet.isSubmitted();
        if (!locked) {
            return submitted ? CallsStatus.SUBMITTED : CallsStatus.OPEN;
        }
        return submitted && !CallService.CARRIED_OVER.equals(sheet.getNote()) ? CallsStatus.SUBMITTED : CallsStatus.CARRIED_OVER;
    }

    private Map<Long, CallSheet> sheets(List<Team> teams, Integer month) {
        Map<Long, CallSheet> out = new HashMap<>();
        if (month != null && !teams.isEmpty()) {
            for (CallSheet sheet : sheets.findByTeamIdInAndMonthIndex(teams.stream().map(Team::getId).toList(), month)) {
                out.put(sheet.getTeamId(), sheet);
            }
        }
        return out;
    }

    private Map<Long, Long> owners(List<Team> teams) {
        List<String> emails = teams.stream().map(Team::getOwnerEmail).filter(Objects::nonNull).toList();
        Map<String, Long> byEmail = new HashMap<>();
        if (!emails.isEmpty()) {
            for (User user : users.findByEmailIn(emails)) {
                byEmail.put(user.getEmail(), user.getId());
            }
        }
        Map<Long, Long> out = new HashMap<>();
        for (Team team : teams) {
            if (team.getOwnerEmail() != null && byEmail.containsKey(team.getOwnerEmail())) {
                out.put(team.getId(), byEmail.get(team.getOwnerEmail()));
            }
        }
        return out;
    }
}
