package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.StockRepository;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Adding a stock nobody holds by dropping one from the same roster spot. A stock that has never been
// dropped is first come, first served. A dropped one sits on waivers for 48 hours: teams place
// claims, and the claim of the team lowest in the standings wins.
@Service
public class FreeAgentService {

    // What a team may still do this month: limit and used count adds, window says if moves are allowed.
    public record Allowance(MoveCalendar.Window window, int limit, int used) {
        public int left() {
            return Math.max(0, limit - used);
        }
    }

    private final RosterService rosters;
    private final CallService calls;
    private final LeagueService league;
    private final SeasonService season;
    private final TradeService trades;
    private final TradeSettingsService settings;
    private final WaiverClaimRepository claims;
    private final LeagueTransactionRepository transactions;
    private final StockRepository stocks;
    private final RosterPrices prices;
    private final MoveCalendar calendar;
    private final MoveNotifications notifications;

    public FreeAgentService(RosterService rosters, CallService calls, LeagueService league, SeasonService season,
                            TradeService trades, TradeSettingsService settings, WaiverClaimRepository claims,
                            LeagueTransactionRepository transactions, StockRepository stocks, RosterPrices prices,
                            MoveCalendar calendar, MoveNotifications notifications) {
        this.rosters = rosters;
        this.calls = calls;
        this.league = league;
        this.season = season;
        this.trades = trades;
        this.settings = settings;
        this.claims = claims;
        this.transactions = transactions;
        this.stocks = stocks;
        this.prices = prices;
        this.calendar = calendar;
        this.notifications = notifications;
    }

    public Allowance allowance(League current, Long teamId) {
        MoveCalendar.Window window = calendar.pickups(current);
        int used = window.open() && teamId != null ? used(current, teamId, window.month()) : 0;
        return new Allowance(window, settings.of(current.getId()).getAddsPerMonth(), used);
    }

    // When each stock on waivers comes off them, by stock id.
    public Map<Integer, Instant> waivers(int leagueId) {
        LeagueRosters held = rosters.rosters(leagueId);
        Map<Integer, Instant> out = new HashMap<>();
        for (LeagueTransaction move : transactions.findByLeagueIdAndTypeAndAtAfterOrderByAtAscIdAsc(leagueId,
                LeagueTransaction.PICKUP, calendar.now().minus(MoveCalendar.WAIVERS))) {
            if (held.holderOf(move.getDropStockId()).isEmpty()) {
                out.put(move.getDropStockId(), move.getAt().plus(MoveCalendar.WAIVERS));
            }
        }
        return out;
    }

    // Adds a free agent at once.
    @Transactional
    public LeagueTransaction add(int leagueId, Team team, String add, String drop) {
        League current = rosters.lock(leagueId);
        Move move = check(current, team, add, drop);
        Instant until = waivers(leagueId).get(move.add().getId());
        if (until != null) {
            throw conflict(move.add().getTicker() + " is on waivers until " + MoveCalendar.time(until)
                    + ". Place a claim instead.");
        }
        return carryOut(current, team, move, false);
    }

    // Asks for a stock on waivers. The claim is settled when the waivers end.
    @Transactional
    public WaiverClaim claim(int leagueId, Team team, String add, String drop) {
        League current = rosters.lock(leagueId);
        Move move = check(current, team, add, drop);
        Instant until = waivers(leagueId).get(move.add().getId());
        if (until == null) {
            throw conflict(move.add().getTicker() + " is not on waivers. You can add it now.");
        }
        if (pending(leagueId).stream()
                .anyMatch(c -> c.getTeamId() == team.getId() && c.getAddStockId() == move.add().getId())) {
            throw conflict("You already have a claim on " + move.add().getTicker() + ".");
        }
        return claims.save(new WaiverClaim(leagueId, team.getId(), move.add().getId(), move.add().getTicker(),
                move.drop(), calendar.now(), until));
    }

    @Transactional
    public void cancelClaim(int leagueId, long claimId, Team team) {
        rosters.lock(leagueId);
        WaiverClaim claim = claims.findById(claimId)
                .filter(c -> c.getLeagueId() == leagueId && c.getTeamId() == team.getId())
                .orElseThrow(() -> new LeagueException(HttpStatus.NOT_FOUND, "There is no such claim."));
        if (!WaiverClaim.PENDING.equals(claim.getStatus())) {
            throw conflict("This claim has already been settled.");
        }
        claim.settle(WaiverClaim.CANCELLED, null, calendar.now());
    }

    public boolean hasDue(League current) {
        Instant now = calendar.now();
        List<WaiverClaim> waiting = pending(current.getId());
        return !waiting.isEmpty() && (!calendar.pickups(current).open()
                || waiting.stream().anyMatch(claim -> !now.isBefore(claim.getSettlesAt())));
    }

    // Settles claims whose waivers have ended, in the order they ended. For each stock the lowest
    // team in the standings goes first; level teams go by who claimed first. A claim that can no
    // longer be carried out (the drop was traded, or the adds are used up) passes to the next team.
    @Transactional(propagation = Propagation.MANDATORY)
    public void settle(League current) {
        Instant now = calendar.now();
        MoveCalendar.Window window = calendar.pickups(current);
        List<WaiverClaim> waiting = pending(current.getId());
        if (!window.open()) {
            waiting.forEach(claim -> claim.settle(WaiverClaim.LOST, window.reason(), now));
            return;
        }
        List<WaiverClaim> due = waiting.stream().filter(claim -> !now.isBefore(claim.getSettlesAt())).toList();
        if (due.isEmpty()) {
            return;
        }
        // How many teams are ahead of each. Level teams share the number.
        List<SeasonService.StandingRow> table = season.standings(current.getId());
        Map<Long, Long> ahead = table.stream().collect(Collectors.toMap(SeasonService.StandingRow::teamId,
                row -> table.stream().filter(other -> other.total() > row.total()).count()));
        Map<Long, Team> teams = league.seatedTeams(current.getId()).stream().collect(Collectors.toMap(Team::getId, t -> t));
        for (int stockId : due.stream().map(WaiverClaim::getAddStockId).distinct().toList()) {
            List<WaiverClaim> lowestFirst = due.stream().filter(claim -> claim.getAddStockId() == stockId)
                    .sorted(Comparator.comparingLong((WaiverClaim c) -> -ahead.getOrDefault(c.getTeamId(), 0L))
                            .thenComparing(WaiverClaim::getPlacedAt).thenComparing(WaiverClaim::getId))
                    .toList();
            award(current, lowestFirst, teams);
        }
    }

    private void award(League current, List<WaiverClaim> lowestFirst, Map<Long, Team> teams) {
        Team winner = null;
        for (WaiverClaim claim : lowestFirst) {
            Team team = teams.get(claim.getTeamId());
            if (winner != null) {
                lose(current, team, claim, claim.getAddTicker() + " went to " + winner.getName()
                        + ", who had priority on waivers.");
                continue;
            }
            Move move;
            try {
                move = check(current, team, claim.getAddTicker(), claim.getDropTicker());
            } catch (LeagueException e) {
                lose(current, team, claim, e.getMessage());
                continue;
            }
            carryOut(current, team, move, true);
            claim.settle(WaiverClaim.WON, null, calendar.now());
            winner = team;
        }
    }

    private void lose(League current, Team team, WaiverClaim claim, String reason) {
        claim.settle(WaiverClaim.LOST, reason, calendar.now());
        notifications.send(current, team, "your claim for " + claim.getAddTicker() + " did not go through", reason);
    }

    private record Move(Stock add, RosterSlot drop, int month) {
    }

    private Move check(League current, Team team, String add, String drop) {
        MoveCalendar.Window window = calendar.pickups(current);
        if (!window.open()) {
            throw conflict(window.reason());
        }
        Stock stock = stock(add);
        int leagueId = current.getId();
        LeagueRosters held = rosters.rosters(leagueId);
        held.holderOf(stock.getId()).ifPresent(slot -> {
            throw conflict(slot.getTeamId() == team.getId() ? stock.getTicker() + " is already on your roster."
                    : stock.getTicker() + " is on another team's roster. Offer them a trade.");
        });
        int spot = RosterSpots.spotForSector(stock.getSector());
        String dropTicker = drop == null ? "" : drop.trim().toUpperCase(Locale.ROOT);
        if (dropTicker.isEmpty()) {
            throw bad("Choose a stock to drop for " + stock.getTicker() + ".");
        }
        RosterSlot out = held.holding(team.getId(), dropTicker)
                .orElseThrow(() -> conflict("You can't drop " + dropTicker + " because it isn't on your roster."));
        if (out.getSpotId() != spot) {
            throw bad(stock.getTicker() + " and " + dropTicker + " are in different roster spots. Drop your "
                    + RosterSpots.labelFor(spot) + " stock to add it.");
        }
        if (trades.stocksInReview(leagueId).contains(out.getStockId())) {
            throw conflict(dropTicker + " is in a trade that is still in review, so you can't drop it.");
        }
        int month = Math.max(window.month(), out.getFromMonth());
        if (month >= current.getSeasonMonths()) {
            throw conflict("The season ends before this move would count.");
        }
        int limit = settings.of(leagueId).getAddsPerMonth();
        if (limit == 0) {
            throw conflict("This league doesn't allow free-agent adds.");
        }
        if (used(current, team.getId(), month) >= limit) {
            throw conflict("You have used your " + (limit == 1 ? "add" : limit + " adds") + " for " + CallService.label(current, month)
                    + ". You can add again once that month starts.");
        }
        if (prices.lastClose(stock.getId()).isEmpty()) {
            throw conflict(stock.getTicker() + " has no closing price yet, so it can't be scored. Try again after the next close.");
        }
        return new Move(stock, out, month);
    }

    private LeagueTransaction carryOut(League current, Team team, Move move, boolean viaWaivers) {
        String in = move.add().getTicker();
        String out = move.drop().getTicker();
        calls.openSheet(current, team, move.month());
        rosters.change(current, move.month(), List.of(
                new RosterService.Change(team.getId(), move.drop().getStockId(), move.add().getId(), in)));
        calls.moveCall(team.getId(), move.month(), out, in);
        trades.cancelOffersWith(current.getId(), List.of(move.drop().getStockId()), out + " was dropped.");
        String from = ", from " + CallService.label(current, move.month());
        league.log(current.getId(), "ADD", team.getName() + " added " + in + (viaWaivers ? " off waivers" : "") + from);
        league.log(current.getId(), "DROP", team.getName() + " dropped " + out + from);
        if (viaWaivers) {
            notifications.send(current, team, "you got " + in + " off waivers", "You added " + in + " and dropped " + out
                    + from + ". " + in + " took over " + out + "'s call. Check your calls before they lock.");
        }
        return transactions.save(LeagueTransaction.pickup(current.getId(), move.drop(), move.add().getId(), in,
                move.month(), viaWaivers, calendar.now()));
    }

    private int used(League current, long teamId, int month) {
        return transactions.countByLeagueIdAndTeamIdAndTypeAndEffectiveMonth(current.getId(), teamId,
                LeagueTransaction.PICKUP, month);
    }

    private List<WaiverClaim> pending(int leagueId) {
        return claims.findByLeagueIdAndStatusOrderBySettlesAtAscIdAsc(leagueId, WaiverClaim.PENDING);
    }

    private Stock stock(String ticker) {
        String wanted = ticker == null ? "" : ticker.trim();
        return stocks.findAll().stream().filter(s -> s.getTicker().equalsIgnoreCase(wanted)).findFirst()
                .filter(s -> RosterSpots.spotForSector(s.getSector()) > 0)
                .orElseThrow(() -> bad(wanted.isEmpty() ? "Choose a stock to add." : "Unknown ticker: " + wanted + "."));
    }

    private static LeagueException bad(String message) {
        return new LeagueException(HttpStatus.BAD_REQUEST, message);
    }

    private static LeagueException conflict(String message) {
        return new LeagueException(HttpStatus.CONFLICT, message);
    }
}
