package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.repository.StockRepository;
import com.alphadraft.skeleton.repository.UserRepository;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// The player's view of the leagues: the list of leagues, joining one, the draft, monthly calls and
// standings. Running a league is in LeagueManageController, invites are in InviteController, and the
// site admin's endpoints are in AdminLeagueController.
@RestController
@RequestMapping("/leagues")
public class LeagueController {

    // One league in the list, with where the signed-in player stands in it. inviteCode is there only for
    // the league's players and whoever manages it; canManage is true for the commissioner and the site admin.
    public record LeagueCard(int id, String name, LeagueStatus status, int leagueSize, int seasonMonths,
                             String firstMonth, int currentMonth, int acceptedCount, String myStatus,
                             String myTeamName, String champion, Instant draftAt, boolean canManage,
                             @JsonProperty("isCommissioner") boolean isCommissioner, String commissionerTeamName,
                             String inviteCode) {
    }

    // ownerId is the owner's user id, for opening their profile. Null for bots.
    public record TeamRow(long id, String name, String color, boolean bot, String status, Long ownerId) {
    }

    public record RosterSpot(int spot, String label, String ticker, String name, BigDecimal price) {
    }

    public record MyTeam(long id, String name, String color, List<RosterSpot> roster) {
    }

    // The last four fields follow the same rules as on LeagueCard.
    public record Summary(int id, String name, LeagueStatus status, int leagueSize, int seasonMonths, Instant draftAt,
                          String firstMonth, int currentMonth, List<String> monthLabels, int finalizedMonths,
                          int acceptedCount, MyTeam myTeam, String myRequest, List<TeamRow> teams, String champion,
                          boolean canManage, @JsonProperty("isCommissioner") boolean isCommissioner,
                          String commissionerTeamName, String inviteCode) {
    }

    public record DraftPickView(int overall, int round, int spot, String spotLabel, long teamId, String teamName,
                                String teamColor, String ticker) {
    }

    public record Eligible(String ticker, String name, String sector) {
    }

    // What each round picks from, e.g. round 2: "Financials / Real Estate".
    public record DraftRound(int round, int spot, String label, List<String> sectors) {
    }

    // myTeamId, myNextOverall and picksUntilMyTurn (0 = on the clock) are null for someone without a team
    // or with no pick left; serverTime lets the countdown ignore a wrong clock on the player's device.
    // teamsInRoom has the ids of the teams whose owner has the draft room open.
    public record DraftView(LeagueStatus status, Integer currentOverall, boolean myTurn, String onTheClock,
                            Instant onTheClockUntil, List<DraftPickView> picks, List<Eligible> eligible,
                            Long myTeamId, Integer myNextOverall, Integer picksUntilMyTurn, boolean myAutodraft,
                            int pickSeconds, Instant draftAt, Instant serverTime, List<DraftRound> rounds,
                            List<Long> teamsInRoom) {
    }

    // The same in every league: round n picks from the nth roster spot (see SnakeDraft).
    private static final List<DraftRound> ROUNDS = RosterSpots.ALL.stream()
            .map(spot -> new DraftRound(RosterSpots.ALL.indexOf(spot) + 1, spot.id(), spot.label(), spot.sectors())).toList();

    public record OwnerRow(String ticker, long teamId, String teamName, String teamColor) {
    }

    public record PickBody(String ticker) {
    }

    public record CallsBody(Map<String, String> directions, String levered) {
    }

    private final LeagueService league;
    private final DraftService draft;
    private final CallService calls;
    private final SeasonService season;
    private final StockRepository stocks;
    private final DailyPriceRepository prices;
    private final UserRepository users;
    private final TrophyRepository trophies;
    private final DraftPresence presence;
    private final Clock clock;

    private final LeagueNotifications notifications;

    public LeagueController(LeagueService league, DraftService draft, CallService calls, SeasonService season,
                            StockRepository stocks, DailyPriceRepository prices, UserRepository users,
                            TrophyRepository trophies, DraftPresence presence, Clock clock,
                            LeagueNotifications notifications) {
        this.notifications = notifications;
        this.league = league;
        this.draft = draft;
        this.calls = calls;
        this.season = season;
        this.stocks = stocks;
        this.prices = prices;
        this.users = users;
        this.trophies = trophies;
        this.presence = presence;
        this.clock = clock;
    }

    // The player's teams, the seated players and the trophies are each read once for the whole list,
    // not once per league.
    @GetMapping
    public List<LeagueCard> leagues(Authentication principal) {
        Map<Integer, Team> mine = new HashMap<>();
        for (Team team : league.teamsOwnedBy(principal.getName())) {
            mine.putIfAbsent(team.getLeagueId(), team);
        }
        Map<Integer, List<Team>> players = new HashMap<>();
        for (Team team : league.seatedTeamsInEveryLeague()) {
            if (!team.isBot()) {
                players.computeIfAbsent(team.getLeagueId(), id -> new ArrayList<>()).add(team);
            }
        }
        Map<Integer, String> trophyWinners = new HashMap<>();
        for (Trophy trophy : trophies.findAll()) {
            trophyWinners.put(trophy.getLeagueId(), trophy.getTeamName());
        }
        List<LeagueCard> cards = new ArrayList<>();
        for (League current : league.all()) {
            Team team = mine.get(current.getId());
            List<Team> accepted = players.getOrDefault(current.getId(), List.of());
            cards.add(new LeagueCard(current.getId(), current.getName(), current.getStatus(), current.getLeagueSize(),
                    current.getSeasonMonths(), current.getFirstMonth(), current.getCurrentMonth(),
                    accepted.size(),
                    team == null ? null : team.getStatus().name(), team == null ? null : team.getName(),
                    champion(current, trophyWinners.get(current.getId())), current.getDraftAt(),
                    LeagueAccess.canManage(current, principal), current.isRunBy(principal.getName()),
                    commissionerTeam(current, accepted), inviteCodeFor(current, team, principal)));
        }
        return cards;
    }

    @GetMapping("/{leagueId}")
    public Summary summary(@PathVariable int leagueId, Authentication principal) {
        return buildSummary(leagueId, principal);
    }

    @PostMapping("/{leagueId}/join")
    public ResponseEntity<Summary> join(@PathVariable int leagueId, Authentication principal,
                                        @RequestBody Map<String, String> body) {
        Team team = league.join(leagueId, principal.getName(), body == null ? null : body.get("teamName"));
        notifications.joinRequested(league.league(leagueId), team);
        return ResponseEntity.status(HttpStatus.CREATED).body(buildSummary(leagueId, principal));
    }

    @GetMapping("/{leagueId}/draft")
    public DraftView draftBoard(@PathVariable int leagueId, Principal principal) {
        return buildDraft(leagueId, principal.getName());
    }

    @PostMapping("/{leagueId}/draft/picks")
    public DraftView pick(@PathVariable int leagueId, Principal principal, @RequestBody PickBody body) {
        draft.pick(leagueId, principal.getName(), body == null ? null : body.ticker());
        return buildDraft(leagueId, principal.getName());
    }

    @GetMapping("/{leagueId}/owners")
    public List<OwnerRow> owners(@PathVariable int leagueId) {
        List<OwnerRow> rows = new ArrayList<>();
        Map<Long, Team> teams = teamIndex(leagueId);
        for (RosterSlot pick : calls.owners(leagueId)) {
            Team team = teams.get(pick.getTeamId());
            if (pick.getTicker() != null && team != null) {
                rows.add(new OwnerRow(pick.getTicker(), pick.getTeamId(), team.getName(), team.getColor()));
            }
        }
        return rows;
    }

    // This month's calls priced against today's closes, for the signed-in player's team.
    @GetMapping("/{leagueId}/live")
    public List<SeasonService.LiveRow> live(@PathVariable int leagueId, Principal principal) {
        return league.teamOf(leagueId, principal.getName())
                .filter(t -> t.getStatus() == TeamStatus.ACCEPTED)
                .map(t -> season.liveBreakdown(leagueId, t.getId()))
                .orElse(List.of());
    }

    @GetMapping("/{leagueId}/standings")
    public List<SeasonService.StandingRow> standings(@PathVariable int leagueId) {
        return season.standings(leagueId);
    }

    @GetMapping("/{leagueId}/calls/{month}")
    public CallService.CallSheetView myCalls(@PathVariable int leagueId, Principal principal, @PathVariable int month) {
        return calls.viewOwn(leagueId, principal.getName(), month);
    }

    @PutMapping("/{leagueId}/calls/{month}")
    public CallService.CallSheetView saveCalls(@PathVariable int leagueId, Principal principal,
                                               @PathVariable int month, @RequestBody CallsBody body) {
        return calls.save(leagueId, principal.getName(), month,
                body == null ? null : body.directions(), body == null ? null : body.levered());
    }

    @PostMapping("/{leagueId}/calls/{month}/submit")
    public CallService.CallSheetView submitCalls(@PathVariable int leagueId, Principal principal,
                                                 @PathVariable int month) {
        return calls.submit(leagueId, principal.getName(), month);
    }

    @GetMapping("/{leagueId}/teams/{teamId}/calls/{month}")
    public CallService.CallSheetView teamCalls(@PathVariable int leagueId, Principal principal,
                                               @PathVariable long teamId, @PathVariable int month) {
        return calls.viewFor(leagueId, principal.getName(), teamId, month);
    }

    private String champion(League current) {
        if (current.getStatus() != LeagueStatus.COMPLETE) {
            return null;
        }
        return champion(current, trophies.findByLeagueId(current.getId()).map(Trophy::getTeamName).orElse(null));
    }

    // The trophy winner, or the top of the table when a bot won (no trophy).
    private String champion(League current, String trophyWinner) {
        if (current.getStatus() != LeagueStatus.COMPLETE) {
            return null;
        }
        if (trophyWinner != null) {
            return trophyWinner;
        }
        return season.standings(current.getId()).stream().findFirst().map(SeasonService.StandingRow::name).orElse(null);
    }

    private static String commissionerTeam(League current, List<Team> seated) {
        return seated.stream().filter(team -> current.isRunBy(team.getOwnerEmail())).map(Team::getName)
                .findFirst().orElse(null);
    }

    // The link to share, for the league's players and whoever manages it. Nobody else may see it: having
    // it is enough to join.
    private static String inviteCodeFor(League current, Team mine, Authentication caller) {
        boolean member = mine != null && mine.getStatus() == TeamStatus.ACCEPTED;
        return member || LeagueAccess.canManage(current, caller) ? current.getInviteCode() : null;
    }

    private Summary buildSummary(int leagueId, Authentication caller) {
        String email = caller.getName();
        League current = league.league(leagueId);
        Team mine = league.teamOf(leagueId, email).orElse(null);
        MyTeam myTeam = null;
        String myRequest = null;
        if (mine != null) {
            if (mine.getStatus() == TeamStatus.ACCEPTED) {
                myTeam = new MyTeam(mine.getId(), mine.getName(), mine.getColor(), rosterSpots(mine.getId()));
            } else {
                myRequest = mine.getStatus().name();
            }
        }
        List<Team> seated = league.seatedTeams(leagueId);
        // Every owner's user id in one query.
        Map<String, Long> userIds = new HashMap<>();
        List<String> owners = seated.stream().map(Team::getOwnerEmail).filter(Objects::nonNull).toList();
        if (!owners.isEmpty()) {
            for (User user : users.findByEmailIn(owners)) {
                userIds.put(user.getEmail(), user.getId());
            }
        }
        List<TeamRow> teams = new ArrayList<>();
        for (Team team : seated) {
            teams.add(new TeamRow(team.getId(), team.getName(), team.getColor(), team.isBot(), team.getStatus().name(),
                    team.getOwnerEmail() == null ? null : userIds.get(team.getOwnerEmail())));
        }
        int accepted = (int) seated.stream().filter(t -> !t.isBot()).count();
        return new Summary(current.getId(), current.getName(), current.getStatus(), current.getLeagueSize(),
                current.getSeasonMonths(), current.getDraftAt(), current.getFirstMonth(), current.getCurrentMonth(),
                CallService.labels(current), season.finalizedMonths(current), accepted, myTeam, myRequest, teams,
                champion(current), LeagueAccess.canManage(current, caller), current.isRunBy(email),
                commissionerTeam(current, seated), inviteCodeFor(current, mine, caller));
    }

    private List<RosterSpot> rosterSpots(long teamId) {
        Map<Integer, Stock> byId = stockIndex();
        Map<Integer, BigDecimal> latest = new HashMap<>();
        for (DailyPrice price : prices.findLatestForEachStock()) {
            latest.put(price.getStockId(), price.getClosePrice());
        }
        List<RosterSpot> out = new ArrayList<>();
        for (RosterSlot pick : calls.rosterPicks(teamId)) {
            Stock stock = byId.get(pick.getStockId());
            out.add(new RosterSpot(pick.getSpotId(), RosterSpots.labelFor(pick.getSpotId()), pick.getTicker(),
                    stock == null ? "" : stock.getName(), latest.get(pick.getStockId())));
        }
        return out;
    }

    private DraftView buildDraft(int leagueId, String email) {
        League current = league.league(leagueId);
        Map<Long, Team> teams = teamIndex(leagueId);
        Team mine = teams.values().stream().filter(t -> email.equalsIgnoreCase(t.getOwnerEmail())).findFirst().orElse(null);
        List<DraftPickView> picks = new ArrayList<>();
        DraftPick turn = null;
        DraftPick myNext = null;
        Set<Integer> taken = new HashSet<>();
        for (DraftPick pick : draft.board(leagueId)) {
            Team team = teams.get(pick.getTeamId());
            if (team == null) {
                continue;
            }
            picks.add(new DraftPickView(pick.getOverall(), pick.getRound(), pick.getSpotId(),
                    RosterSpots.labelFor(pick.getSpotId()), pick.getTeamId(), team.getName(), team.getColor(), pick.getTicker()));
            if (pick.getStockId() != null) {
                taken.add(pick.getStockId());
            } else if (turn == null) {
                turn = pick;
            }
            if (myNext == null && mine != null && pick.getStockId() == null && pick.getTeamId() == mine.getId()) {
                myNext = pick;
            }
        }
        boolean myTurn = false;
        String onClock = null;
        List<Eligible> eligible = new ArrayList<>();
        if (turn != null && current.getStatus() == LeagueStatus.DRAFTING) {
            Team onTurn = teams.get(turn.getTeamId());
            onClock = onTurn.getName();
            myTurn = onTurn.getOwnerEmail() != null && onTurn.getOwnerEmail().equalsIgnoreCase(email);
            if (myTurn) {
                for (Stock stock : stocks.findAll()) {
                    if (RosterSpots.spotForSector(stock.getSector()) == turn.getSpotId() && !taken.contains(stock.getId())) {
                        eligible.add(new Eligible(stock.getTicker(), stock.getName(), stock.getSector()));
                    }
                }
                eligible.sort(Comparator.comparing(Eligible::ticker));
            }
        }
        Instant until = turn == null ? null : turn.getDeadline();
        if (mine != null) {
            presence.seen(mine.getId());
        }
        return new DraftView(current.getStatus(), turn == null ? null : turn.getOverall(), myTurn, onClock, until, picks, eligible,
                mine == null ? null : mine.getId(), myNext == null ? null : myNext.getOverall(),
                myNext == null ? null : myNext.getOverall() - turn.getOverall(), mine != null && draft.isAutodrafting(mine),
                current.getPickSeconds(), current.getDraftAt(), clock.instant(), ROUNDS,
                presence.present(List.copyOf(teams.keySet())));
    }

    private Map<Long, Team> teamIndex(int leagueId) {
        Map<Long, Team> out = new HashMap<>();
        for (Team team : league.seatedTeams(leagueId)) {
            out.put(team.getId(), team);
        }
        return out;
    }

    private Map<Integer, Stock> stockIndex() {
        Map<Integer, Stock> out = new HashMap<>();
        for (Stock stock : stocks.findAll()) {
            out.put(stock.getId(), stock);
        }
        return out;
    }
}
