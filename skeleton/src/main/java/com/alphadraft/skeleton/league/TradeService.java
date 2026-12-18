package com.alphadraft.skeleton.league;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Trades between two teams: offering, answering, the commissioner's review, and carrying a trade out.
// Every change holds the league's lock (RosterService.lock), so a stock can only move once at a time.
@Service
public class TradeService {

    static final int MAX_MESSAGE = 300;
    private static final List<String> OPEN = List.of(TradeStatus.PROPOSED.name(), TradeStatus.ACCEPTED.name());

    private final RosterService rosters;
    private final CallService calls;
    private final LeagueService league;
    private final TradeRepository trades;
    private final LeagueTransactionRepository transactions;
    private final TradeSettingsService settings;
    private final MoveCalendar calendar;
    private final RosterPrices prices;
    private final MoveNotifications notifications;

    public TradeService(RosterService rosters, CallService calls, LeagueService league, TradeRepository trades,
                        LeagueTransactionRepository transactions, TradeSettingsService settings, MoveCalendar calendar,
                        RosterPrices prices, MoveNotifications notifications) {
        this.rosters = rosters;
        this.calls = calls;
        this.league = league;
        this.trades = trades;
        this.transactions = transactions;
        this.settings = settings;
        this.calendar = calendar;
        this.prices = prices;
        this.notifications = notifications;
    }

    // Offers give for get. counterTo is the offer this one answers, which is turned down with it.
    // A bot answers on the spot, so the trade may come back executed or rejected.
    @Transactional
    public Trade propose(int leagueId, Team from, long toTeamId, List<String> give, List<String> get, String message,
                         Long counterTo) {
        League current = rosters.lock(leagueId);
        TradeSettings rules = settings.of(leagueId);
        MoveCalendar.Window window = requireOpen(calendar.trades(current, rules.isReviewEnabled()));
        Team to = league.seatedTeams(leagueId).stream().filter(team -> team.getId() == toTeamId).findFirst()
                .orElseThrow(() -> new LeagueException(HttpStatus.NOT_FOUND, "No such team in this league."));
        if (to.getId() == from.getId()) {
            throw bad("Pick another team to trade with.");
        }
        String note = message == null || message.isBlank() ? null : message.trim();
        if (note != null && note.length() > MAX_MESSAGE) {
            throw bad("Messages are " + MAX_MESSAGE + " characters or fewer.");
        }
        List<Trade.Item> items = items(current, from, to, clean(give), clean(get));
        Trade countered = counterTo == null ? null : find(leagueId, counterTo);
        if (countered != null && (countered.getToTeamId() != from.getId() || countered.getFromTeamId() != toTeamId)) {
            throw bad("That offer was not made to you by " + to.getName() + ".");
        }
        if (to.isBot()) {
            requireBotCanAnswer(current, rules, from, to);
        } else if (pending(leagueId, TradeStatus.PROPOSED).stream().anyMatch(open -> open.getFromTeamId() == from.getId()
                && open.getToTeamId() == toTeamId && stocks(open.getItems()).equals(stocks(items)))) {
            throw conflict("You have already offered " + to.getName() + " this trade.");
        }
        if (countered != null && countered.getStatus() == TradeStatus.PROPOSED) {
            countered.end(TradeStatus.REJECTED, from.getName() + " made a counter-offer.", calendar.now());
        }
        Trade trade = trades.save(new Trade(leagueId, from.getId(), to.getId(), items, note, calendar.now(),
                calendar.offerExpiry(current), CallService.upcomingMonth(current)));
        if (to.isBot()) {
            answerForBot(current, trade, from, to);
        } else {
            notifications.send(current, to, "trade offer from " + from.getName(),
                    "Hi " + to.getName() + ",\n\n" + from.getName() + " offers you " + tickers(trade, true) + " for "
                            + tickers(trade, false) + ". It would count from " + window.label()
                            + (note == null ? "" : ".\n\nThey say: \"" + note + "\"") + "\n\nAnswer by "
                            + MoveCalendar.time(trade.getExpiresAt()) + " in the Trades tab.");
        }
        return trade;
    }

    @Transactional
    public Trade accept(int leagueId, long tradeId, Team by) {
        League current = rosters.lock(leagueId);
        Trade trade = find(leagueId, tradeId);
        if (trade.getToTeamId() != by.getId()) {
            throw forbidden(trade.getFromTeamId() == by.getId() ? "Only the other team can accept your offer."
                    : "This offer was not made to you.");
        }
        requireProposed(current, trade);
        requireStillHeld(trade);
        accept(current, trade);
        Team from = team(trade.getFromTeamId(), leagueId);
        notifications.send(current, from, by.getName() + " accepted your trade",
                "You get " + tickers(trade, false) + " for " + tickers(trade, true) + ", counting from "
                        + CallService.label(current, trade.getEffectiveMonth()) + "."
                        + (trade.getStatus() == TradeStatus.ACCEPTED
                        ? " The commissioner can veto it until " + MoveCalendar.time(trade.getReviewEndsAt()) + "."
                        : callsHint(current, trade)));
        return trade;
    }

    @Transactional
    public Trade reject(int leagueId, long tradeId, Team by) {
        League current = rosters.lock(leagueId);
        Trade trade = find(leagueId, tradeId);
        if (trade.getToTeamId() != by.getId()) {
            throw forbidden("This offer was not made to you.");
        }
        requireProposed(current, trade);
        trade.end(TradeStatus.REJECTED, null, calendar.now());
        notifications.send(current, team(trade.getFromTeamId(), leagueId), by.getName() + " turned down your trade",
                by.getName() + " turned down " + tickers(trade, true) + " for " + tickers(trade, false) + ".");
        return trade;
    }

    @Transactional
    public Trade cancel(int leagueId, long tradeId, Team by) {
        League current = rosters.lock(leagueId);
        Trade trade = find(leagueId, tradeId);
        if (trade.getFromTeamId() != by.getId()) {
            throw forbidden("Only the team that made an offer can cancel it.");
        }
        requireProposed(current, trade);
        trade.end(TradeStatus.CANCELLED, null, calendar.now());
        return trade;
    }

    // The caller has checked that the player manages the league. vetoer is their own team, if they
    // have one: nobody judges their own trade, so theirs goes through when the 24 hours are up.
    @Transactional
    public Trade veto(int leagueId, long tradeId, Team vetoer, String reason) {
        League current = rosters.lock(leagueId);
        Trade trade = find(leagueId, tradeId);
        if (vetoer != null && trade.involvesTeam(vetoer.getId())) {
            throw forbidden("You can't veto a trade your own team is in.");
        }
        if (trade.getStatus() != TradeStatus.ACCEPTED || !calendar.now().isBefore(trade.getReviewEndsAt())) {
            throw conflict("This trade is not in review, so it can't be vetoed.");
        }
        String why = reason == null || reason.isBlank() ? null : reason.trim();
        if (why != null && why.length() > MAX_MESSAGE) {
            throw bad("Reasons are " + MAX_MESSAGE + " characters or fewer.");
        }
        trade.end(TradeStatus.VETOED, why, calendar.now());
        transactions.save(LeagueTransaction.ofTrade(LeagueTransaction.VETO, trade, trade.getEffectiveMonth(), calendar.now()));
        for (long teamId : List.of(trade.getFromTeamId(), trade.getToTeamId())) {
            notifications.send(current, team(teamId, leagueId), "the commissioner vetoed a trade",
                    describe(current, trade) + " was vetoed, so both rosters stay as they were."
                            + (why == null ? "" : "\n\nReason: " + why));
        }
        return trade;
    }

    // Ends offers that have run out and completes trades whose review is over. closing is true just
    // before the open month locks, which ends every offer made for it. The caller holds the lock.
    @Transactional(propagation = Propagation.MANDATORY)
    public void settle(League current, boolean closing) {
        Instant now = calendar.now();
        int open = CallService.upcomingMonth(current);
        for (Trade trade : pending(current.getId(), TradeStatus.PROPOSED)) {
            if (closing || trade.getOfferedForMonth() != open) {
                trade.end(TradeStatus.EXPIRED, CallService.label(current, trade.getOfferedForMonth())
                        + " calls locked before it was answered.", now);
            } else if (!now.isBefore(trade.getExpiresAt())) {
                trade.end(TradeStatus.EXPIRED, "It was not answered in time.", now);
            }
        }
        for (Trade trade : pending(current.getId(), TradeStatus.ACCEPTED)) {
            if (now.isBefore(trade.getReviewEndsAt()) && open >= 0) {
                continue;
            }
            if (open < 0 || Math.max(open, trade.getEffectiveMonth()) > MoveCalendar.lastTradeMonth(current)) {
                trade.end(TradeStatus.CANCELLED, "The trade deadline passed before the review ended.", now);
            } else {
                execute(current, trade);
            }
        }
    }

    public boolean hasDue(League current) {
        Instant now = calendar.now();
        int open = CallService.upcomingMonth(current);
        return trades.findByLeagueIdAndStatusInOrderByCreatedAtAscIdAsc(current.getId(), OPEN).stream().anyMatch(trade ->
                trade.getStatus() == TradeStatus.PROPOSED
                        ? trade.getOfferedForMonth() != open || !now.isBefore(trade.getExpiresAt())
                        : open < 0 || !now.isBefore(trade.getReviewEndsAt()));
    }

    // Offers naming a stock that has just moved (or been promised) can no longer happen.
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelOffersWith(int leagueId, Collection<Integer> stockIds, String reason) {
        for (Trade trade : pending(leagueId, TradeStatus.PROPOSED)) {
            if (stockIds.stream().anyMatch(trade::involvesStock)) {
                trade.end(TradeStatus.CANCELLED, reason, calendar.now());
            }
        }
    }

    // Stocks promised in a trade that is still in review. They cannot be traded or dropped meanwhile.
    public Set<Integer> stocksInReview(int leagueId) {
        return pending(leagueId, TradeStatus.ACCEPTED).stream().flatMap(trade -> stocks(trade.getItems()).stream())
                .collect(Collectors.toSet());
    }

    private void accept(League current, Trade trade) {
        boolean reviewed = settings.of(current.getId()).isReviewEnabled();
        MoveCalendar.Window window = requireOpen(calendar.trades(current, reviewed));
        Instant now = calendar.now();
        Instant reviewEnds = reviewed ? now.plus(MoveCalendar.REVIEW) : null;
        int month = effectiveMonth(current, trade, window.month());
        trade.accept(month, reviewEnds, now);
        cancelOffersWith(current.getId(), stocks(trade.getItems()),
                "One of its stocks was traded in another deal.");
        if (!reviewed) {
            execute(current, trade);
        }
    }

    // A stock that is itself still on its way to a team can only move on from when it arrives.
    private int effectiveMonth(League current, Trade trade, int earliest) {
        Set<Integer> moving = stocks(trade.getItems());
        int month = Math.max(earliest, rosters.rosters(current.getId()).held().stream()
                .filter(slot -> moving.contains(slot.getStockId()))
                .mapToInt(RosterSlot::getFromMonth).max().orElse(earliest));
        if (month > MoveCalendar.lastTradeMonth(current)) {
            throw conflict("One of these stocks arrives too late to be traded again before the deadline.");
        }
        return month;
    }

    private void execute(League current, Trade trade) {
        int month = effectiveMonth(current, trade, Math.max(trade.getEffectiveMonth(), CallService.upcomingMonth(current)));
        Team from = team(trade.getFromTeamId(), current.getId());
        Team to = team(trade.getToTeamId(), current.getId());
        calls.openSheet(current, from, month);
        calls.openSheet(current, to, month);
        List<RosterService.Change> changes = new ArrayList<>();
        for (Trade.Item item : trade.getItems()) {
            changes.add(new RosterService.Change(from.getId(), item.getGiveStockId(), item.getGetStockId(), item.getGetTicker()));
            changes.add(new RosterService.Change(to.getId(), item.getGetStockId(), item.getGiveStockId(), item.getGiveTicker()));
        }
        rosters.change(current, month, changes);
        for (Trade.Item item : trade.getItems()) {
            calls.moveCall(from.getId(), month, item.getGiveTicker(), item.getGetTicker());
            calls.moveCall(to.getId(), month, item.getGetTicker(), item.getGiveTicker());
        }
        boolean reviewed = trade.getReviewEndsAt() != null;
        trade.execute(month, calendar.now());
        transactions.save(LeagueTransaction.ofTrade(LeagueTransaction.TRADE, trade, month, calendar.now()));
        league.log(current.getId(), "TRADE", describe(current, trade) + ", from " + CallService.label(current, month));
        if (reviewed) {
            for (Team team : List.of(from, to)) {
                notifications.send(current, team, "your trade went through",
                        describe(current, trade) + ", counting from " + CallService.label(current, month) + "."
                                + callsHint(current, trade));
            }
        }
    }

    // Bots trade on momentum: yes when what they get has done at least as well as what they give,
    // over three months. The reason says exactly how it came out.
    private void answerForBot(League current, Trade trade, Team from, Team bot) {
        Set<Integer> all = stocks(trade.getItems());
        RosterPrices.Momentum momentum = prices.momentum(all).orElse(null);
        if (momentum == null) {
            trade.end(TradeStatus.REJECTED, "Declined: there is not enough price history to compare these stocks.", calendar.now());
            return;
        }
        double incoming = trade.getItems().stream().mapToDouble(i -> momentum.returns().get(i.getGiveStockId())).average().orElse(0);
        double outgoing = trade.getItems().stream().mapToDouble(i -> momentum.returns().get(i.getGetStockId())).average().orElse(0);
        boolean yes = incoming >= outgoing;
        String verdict = (yes ? "Accepted: " : "Declined: ") + botReason(trade, incoming, outgoing, momentum.period());
        if (yes) {
            trade.explain(verdict);
            accept(current, trade);
        } else {
            trade.end(TradeStatus.REJECTED, verdict, calendar.now());
        }
    }

    // "XOM is up 8.1% over 3 months vs CVX's 2.4%."
    private static String botReason(Trade trade, double incoming, double outgoing, String period) {
        String in = tickers(trade, true);
        String out = tickers(trade, false);
        if (trade.getItems().size() == 1) {
            return String.format(Locale.US, "%s is %s %.1f%% %s vs %s's %+.1f%%.", in, incoming < 0 ? "down" : "up",
                    Math.abs(incoming), period, out, outgoing);
        }
        return String.format(Locale.US, "%s averaged %+.1f%% %s vs %+.1f%% for %s.", in, incoming, period, outgoing, out);
    }

    private void requireBotCanAnswer(League current, TradeSettings rules, Team from, Team bot) {
        if (!rules.isBotsTrade()) {
            throw conflict("Bots don't trade in this league.");
        }
        int month = CallService.upcomingMonth(current);
        if (trades.existsByLeagueIdAndFromTeamIdAndToTeamIdAndOfferedForMonth(current.getId(), from.getId(), bot.getId(), month)) {
            throw conflict("You have already made " + bot.getName() + " an offer this month. Bots take one offer per team a month.");
        }
    }

    // Pairs the two lists up by roster spot, and refuses anything that would leave a spot empty or full twice.
    private List<Trade.Item> items(League current, Team from, Team to, List<String> give, List<String> get) {
        if (give.isEmpty() || get.isEmpty()) {
            throw bad("Pick at least one stock from each team.");
        }
        LeagueRosters held = rosters.rosters(current.getId());
        List<RosterSlot> giving = give.stream().map(ticker -> held.holding(from.getId(), ticker)
                .orElseThrow(() -> conflict("You can't trade " + ticker + " because it isn't on your roster."))).toList();
        List<RosterSlot> getting = get.stream().map(ticker -> held.holding(to.getId(), ticker)
                .orElseThrow(() -> conflict(ticker + " isn't on " + to.getName() + "'s roster."))).toList();
        Set<Integer> givingSpots = giving.stream().map(RosterSlot::getSpotId).collect(Collectors.toCollection(TreeSet::new));
        Set<Integer> gettingSpots = getting.stream().map(RosterSlot::getSpotId).collect(Collectors.toCollection(TreeSet::new));
        if (!givingSpots.equals(gettingSpots) || giving.size() != getting.size()) {
            throw bad("Each stock has to be swapped for one in the same roster spot. You are giving "
                    + spots(givingSpots) + " for " + spots(gettingSpots) + ".");
        }
        Set<Integer> inReview = stocksInReview(current.getId());
        Stream.concat(giving.stream(), getting.stream()).filter(slot -> inReview.contains(slot.getStockId())).findFirst()
                .ifPresent(slot -> {
                    throw conflict(slot.getTicker() + " is in another trade that is still in review.");
                });
        return giving.stream().sorted((a, b) -> Integer.compare(a.getSpotId(), b.getSpotId()))
                .map(slot -> new Trade.Item(slot, getting.stream().filter(other -> other.getSpotId() == slot.getSpotId())
                        .findFirst().orElseThrow()))
                .toList();
    }

    private void requireProposed(League current, Trade trade) {
        switch (trade.getStatus()) {
            case PROPOSED -> {
                if (!calendar.now().isBefore(trade.getExpiresAt())
                        || trade.getOfferedForMonth() != CallService.upcomingMonth(current)) {
                    throw conflict("This offer has expired.");
                }
            }
            case ACCEPTED, EXECUTED -> throw conflict("This offer has already been accepted.");
            case REJECTED -> throw conflict("This offer has already been turned down.");
            case CANCELLED -> throw conflict("This offer was cancelled."
                    + (trade.getReason() == null ? "" : " " + trade.getReason()));
            case EXPIRED -> throw conflict("This offer has expired.");
            case VETOED -> throw conflict("This trade was vetoed.");
        }
    }

    // Offers are cancelled as soon as a stock in them moves, so this only fails if that was missed.
    private void requireStillHeld(Trade trade) {
        LeagueRosters held = rosters.rosters(trade.getLeagueId());
        for (Trade.Item item : trade.getItems()) {
            boolean mine = held.holderOf(item.getGiveStockId()).filter(s -> s.getTeamId() == trade.getFromTeamId()).isPresent();
            boolean theirs = held.holderOf(item.getGetStockId()).filter(s -> s.getTeamId() == trade.getToTeamId()).isPresent();
            if (!mine || !theirs) {
                throw conflict("A stock in this offer has changed hands, so it can't go ahead.");
            }
        }
    }

    private static MoveCalendar.Window requireOpen(MoveCalendar.Window window) {
        if (!window.open()) {
            throw conflict(window.reason());
        }
        return window;
    }

    private List<Trade> pending(int leagueId, TradeStatus status) {
        return trades.findByLeagueIdAndStatusInOrderByCreatedAtAscIdAsc(leagueId, List.of(status.name()));
    }

    private Trade find(int leagueId, long tradeId) {
        return trades.findById(tradeId).filter(trade -> trade.getLeagueId() == leagueId)
                .orElseThrow(() -> new LeagueException(HttpStatus.NOT_FOUND, "There is no such trade."));
    }

    private Team team(long teamId, int leagueId) {
        return league.seatedTeams(leagueId).stream().filter(team -> team.getId() == teamId).findFirst()
                .orElseThrow(() -> new LeagueException(HttpStatus.NOT_FOUND, "No such team in this league."));
    }

    // "Buy the Dip traded NVDA to Hedge Hogs for MSFT"
    private String describe(League current, Trade trade) {
        return team(trade.getFromTeamId(), current.getId()).getName() + " traded " + tickers(trade, true) + " to "
                + team(trade.getToTeamId(), current.getId()).getName() + " for " + tickers(trade, false);
    }

    private static String callsHint(League current, Trade trade) {
        return " The new stocks took over the calls of the ones they replaced. Check your "
                + CallService.label(current, trade.getEffectiveMonth()) + " calls before they lock.";
    }

    static String tickers(Trade trade, boolean given) {
        return trade.getItems().stream().map(item -> given ? item.getGiveTicker() : item.getGetTicker())
                .collect(Collectors.joining(" + "));
    }

    private static String spots(Set<Integer> spotIds) {
        return spotIds.stream().map(RosterSpots::labelFor).collect(Collectors.joining(", "));
    }

    private static Set<Integer> stocks(List<Trade.Item> items) {
        Set<Integer> out = new HashSet<>();
        items.forEach(item -> {
            out.add(item.getGiveStockId());
            out.add(item.getGetStockId());
        });
        return out;
    }

    private static List<String> clean(List<String> tickers) {
        Set<String> out = new LinkedHashSet<>();
        if (tickers != null) {
            tickers.stream().filter(t -> t != null && !t.isBlank()).forEach(t -> out.add(t.trim().toUpperCase(Locale.ROOT)));
        }
        return new ArrayList<>(out);
    }

    private static LeagueException bad(String message) {
        return new LeagueException(HttpStatus.BAD_REQUEST, message);
    }

    private static LeagueException conflict(String message) {
        return new LeagueException(HttpStatus.CONFLICT, message);
    }

    private static LeagueException forbidden(String message) {
        return new LeagueException(HttpStatus.FORBIDDEN, message);
    }
}
