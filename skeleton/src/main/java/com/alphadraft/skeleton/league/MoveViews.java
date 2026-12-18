package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.StockRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// What the trade, add/drop and transactions screens show. Offers are private to their two teams; a
// manager also sees trades in review and vetoes.
@Service
@Transactional(readOnly = true)
public class MoveViews {

    private static final int RECENT = 50;

    public record TeamRef(long id, String name, String color, boolean bot) {
    }

    // Returns are in percent, and null while there are no prices that far back.
    public record StockRef(String ticker, String name, BigDecimal price, Double return1m, Double return3m) {
    }

    // One roster spot of a trade: what the proposer gives, and what it gets.
    public record Swap(int spot, String spotLabel, StockRef give, StockRef get) {
    }

    // effectiveMonth is the month index the trade counts from: fixed once accepted; before that, the
    // month it would count from if accepted now, or null when it can no longer be accepted.
    public record TradeView(long id, TradeStatus status, TeamRef from, TeamRef to, List<Swap> swaps, String message,
                            String reason, Instant createdAt, Instant expiresAt, Instant decidedAt, Instant reviewEndsAt,
                            Integer effectiveMonth, String effectiveLabel, boolean canAnswer, boolean canCancel,
                            boolean canVeto) {
    }

    public record Center(Long myTeamId, boolean canManage, MoveCalendar.Window window, List<TradeView> incoming,
                         List<TradeView> outgoing, List<TradeView> inReview, List<TradeView> history,
                         List<TradeView> league) {
    }

    // arrivesLabel is set on a stock that only joins this roster from a later month.
    public record RosterStock(int spot, String spotLabel, String ticker, String name, String sector, BigDecimal price,
                              Double return1m, Double return3m, String arrivesLabel, boolean inReview) {
    }

    public record TeamRoster(TeamRef team, boolean mine, boolean canOffer, String whyNot, List<RosterStock> stocks) {
    }

    public record TradeDesk(MoveCalendar.Window window, boolean reviewEnabled, Long myTeamId, List<TeamRoster> teams) {
    }

    public record FreeAgent(String ticker, String name, String sector, int spot, BigDecimal price, Double return1m,
                            Double return3m, Instant waiversUntil) {
    }

    public record ClaimView(long id, String add, String drop, int spot, Instant placedAt, Instant settlesAt, String status,
                            String reason) {
    }

    public record SpotView(int spot, String label) {
    }

    public record FreeAgents(MoveCalendar.Window window, int addsPerMonth, int addsUsed, int addsLeft,
                             List<SpotView> spots, List<RosterStock> roster, List<FreeAgent> stocks,
                             List<ClaimView> claims) {
    }

    // One line of the league's log. A PICKUP has spotLabel, add and drop; a TRADE or VETO has swaps.
    public record Entry(long id, String type, Instant at, TeamRef team, TeamRef otherTeam, int effectiveMonth,
                        String effectiveLabel, String spotLabel, String add, String drop, boolean viaWaivers,
                        List<Swap> swaps, String reason) {
    }

    public record Log(List<Entry> entries, int page, int size, long total, boolean hasMore) {
    }

    private final LeagueService league;
    private final RosterService rosters;
    private final TradeRepository trades;
    private final TradeService tradeService;
    private final TradeSettingsService settings;
    private final FreeAgentService freeAgents;
    private final WaiverClaimRepository claims;
    private final LeagueTransactionRepository transactions;
    private final StockRepository stocks;
    private final RosterPrices prices;
    private final MoveCalendar calendar;

    public MoveViews(LeagueService league, RosterService rosters, TradeRepository trades, TradeService tradeService,
                     TradeSettingsService settings, FreeAgentService freeAgents, WaiverClaimRepository claims,
                     LeagueTransactionRepository transactions, StockRepository stocks, RosterPrices prices,
                     MoveCalendar calendar) {
        this.league = league;
        this.rosters = rosters;
        this.trades = trades;
        this.tradeService = tradeService;
        this.settings = settings;
        this.freeAgents = freeAgents;
        this.claims = claims;
        this.transactions = transactions;
        this.stocks = stocks;
        this.prices = prices;
        this.calendar = calendar;
    }

    public Center center(int leagueId, Team mine, boolean canManage) {
        League current = league.league(leagueId);
        List<Trade> ofMine = mine == null ? List.of() : trades.ofTeam(leagueId, mine.getId(), PageRequest.of(0, RECENT * 2));
        List<Trade> inReview = withStatus(leagueId, TradeStatus.ACCEPTED).stream()
                .filter(trade -> canManage || (mine != null && trade.involvesTeam(mine.getId()))).toList();
        List<Trade> done = trades.findByLeagueIdAndStatusOrderByDecidedAtDescIdDesc(leagueId, TradeStatus.EXECUTED.name(),
                PageRequest.of(0, RECENT));
        TradeBook book = new TradeBook(current,
                Stream.of(ofMine, inReview, done).flatMap(List::stream).collect(Collectors.toSet()), mine, canManage);
        List<Trade> waiting = ofMine.stream().filter(trade -> trade.getStatus() == TradeStatus.PROPOSED).toList();
        return new Center(mine == null ? null : mine.getId(), canManage, book.window,
                book.views(waiting.stream().filter(trade -> trade.getToTeamId() == mine.getId())),
                book.views(waiting.stream().filter(trade -> trade.getFromTeamId() == mine.getId())),
                book.views(inReview.stream()),
                book.views(ofMine.stream().filter(trade -> !trade.getStatus().isOpen()).limit(RECENT)),
                book.views(done.stream()));
    }

    public TradeView trade(int leagueId, long tradeId, Team mine, boolean canManage) {
        Trade trade = trades.findById(tradeId).orElseThrow();
        return new TradeBook(league.league(leagueId), List.of(trade), mine, canManage).view(trade);
    }

    // Offers waiting for this team's answer.
    public int waiting(int leagueId, Team mine) {
        return (int) withStatus(leagueId, TradeStatus.PROPOSED).stream()
                .filter(trade -> trade.getToTeamId() == mine.getId()).count();
    }

    // Every team's roster as trades see it: what each will hold once agreed moves have taken effect.
    public TradeDesk desk(int leagueId, Team mine) {
        League current = league.league(leagueId);
        TradeSettings rules = settings.of(leagueId);
        LeagueRosters held = rosters.rosters(leagueId);
        Set<Integer> inReview = tradeService.stocksInReview(leagueId);
        Stocks info = new Stocks(held.held().stream().map(RosterSlot::getStockId).collect(Collectors.toSet()));
        List<TeamRoster> teams = new ArrayList<>();
        for (Team team : league.seatedTeams(leagueId)) {
            boolean own = mine != null && team.getId() == mine.getId();
            String whyNot = team.isBot() && mine != null ? botRefusal(current, rules, mine, team) : null;
            teams.add(new TeamRoster(ref(team), own, !own && whyNot == null, whyNot,
                    held.held(team.getId()).stream().map(slot -> info.rosterStock(current, slot, inReview)).toList()));
        }
        // People first: they are the trades worth talking about.
        teams.sort(Comparator.comparing((TeamRoster row) -> row.team().bot()).thenComparing(row -> row.team().name()));
        return new TradeDesk(calendar.trades(current, rules.isReviewEnabled()), rules.isReviewEnabled(),
                mine == null ? null : mine.getId(), teams);
    }

    private String botRefusal(League current, TradeSettings rules, Team mine, Team bot) {
        if (!rules.isBotsTrade()) {
            return "Bots don't trade in this league.";
        }
        boolean asked = trades.existsByLeagueIdAndFromTeamIdAndToTeamIdAndOfferedForMonth(current.getId(), mine.getId(),
                bot.getId(), CallService.upcomingMonth(current));
        return asked ? "You have made this bot its one offer for the month." : null;
    }

    // Every stock nobody holds, for one roster spot or (spot null) all of them.
    public FreeAgents freeAgents(int leagueId, Integer spot, Team mine) {
        League current = league.league(leagueId);
        FreeAgentService.Allowance allowance = freeAgents.allowance(current, mine == null ? null : mine.getId());
        LeagueRosters held = rosters.rosters(leagueId);
        Set<Integer> taken = held.held().stream().map(RosterSlot::getStockId).collect(Collectors.toSet());
        Map<Integer, Instant> waivers = freeAgents.waivers(leagueId);
        Set<Integer> inReview = tradeService.stocksInReview(leagueId);
        List<RosterSlot> roster = mine == null ? List.of() : held.held(mine.getId());
        List<Stock> free = stocks.findAll().stream()
                .filter(stock -> !taken.contains(stock.getId()) && spotOf(stock) > 0)
                .filter(stock -> spot == null || spotOf(stock) == spot)
                .sorted(Comparator.comparing(Stock::getTicker)).toList();
        Stocks info = new Stocks(Stream.concat(free.stream().map(Stock::getId), roster.stream().map(RosterSlot::getStockId))
                .collect(Collectors.toSet()));
        List<FreeAgent> rows = free.stream().map(stock -> {
            RosterPrices.Quote quote = info.quote(stock.getId());
            return new FreeAgent(stock.getTicker(), stock.getName(), stock.getSector(), spotOf(stock), quote.price(),
                    quote.return1m(), quote.return3m(), waivers.get(stock.getId()));
        }).toList();
        return new FreeAgents(allowance.window(), allowance.limit(), allowance.used(), allowance.left(),
                RosterSpots.ALL.stream().map(s -> new SpotView(s.id(), s.label())).toList(),
                roster.stream().map(slot -> info.rosterStock(current, slot, inReview)).toList(), rows,
                mine == null ? List.of() : claims.findTop10ByLeagueIdAndTeamIdOrderByPlacedAtDescIdDesc(leagueId, mine.getId())
                        .stream().map(this::claim).toList());
    }

    public ClaimView claim(WaiverClaim claim) {
        int spot = stocks.findById(claim.getAddStockId()).map(MoveViews::spotOf).orElse(0);
        return new ClaimView(claim.getId(), claim.getAddTicker(), claim.getDropTicker(), spot, claim.getPlacedAt(),
                claim.getSettlesAt(), claim.getStatus(), claim.getReason());
    }

    public Log log(int leagueId, Team mine, boolean canManage, int page, int size) {
        League current = league.league(leagueId);
        Page<LeagueTransaction> found = transactions.visibleLog(leagueId, mine == null ? -1 : mine.getId(), canManage,
                PageRequest.of(page, size));
        Map<Long, Trade> tradesById = trades.findAllById(found.stream().map(LeagueTransaction::getTradeId)
                .filter(Objects::nonNull).toList()).stream().collect(Collectors.toMap(Trade::getId, trade -> trade));
        TradeBook book = new TradeBook(current, tradesById.values(), mine, canManage);
        List<Entry> entries = found.stream()
                .map(move -> entry(current, move, move.getTradeId() == null ? null : tradesById.get(move.getTradeId()), book))
                .toList();
        return new Log(entries, page, size, found.getTotalElements(), found.hasNext());
    }

    private static Entry entry(League current, LeagueTransaction move, Trade trade, TradeBook book) {
        return new Entry(move.getId(), move.getType(), move.getAt(), book.team(move.getTeamId()),
                move.getOtherTeamId() == null ? null : book.team(move.getOtherTeamId()), move.getEffectiveMonth(),
                CallService.label(current, move.getEffectiveMonth()),
                move.getSpotId() == null ? null : RosterSpots.labelFor(move.getSpotId()), move.getAddTicker(),
                move.getDropTicker(), move.isViaWaivers(), trade == null ? List.of() : book.swaps(trade),
                trade != null && LeagueTransaction.VETO.equals(move.getType()) ? trade.getReason() : null);
    }

    private List<Trade> withStatus(int leagueId, TradeStatus status) {
        return trades.findByLeagueIdAndStatusInOrderByCreatedAtAscIdAsc(leagueId, List.of(status.name()));
    }

    private static int spotOf(Stock stock) {
        return RosterSpots.spotForSector(stock.getSector());
    }

    private static TeamRef ref(Team team) {
        return new TeamRef(team.getId(), team.getName(), team.getColor(), team.isBot());
    }

    // Names and prices of a set of stocks, read once.
    private final class Stocks {
        private final Map<Integer, Stock> byId = new HashMap<>();
        private final Map<Integer, RosterPrices.Quote> quotes;

        Stocks(Set<Integer> ids) {
            if (!ids.isEmpty()) {
                stocks.findAll().forEach(stock -> byId.put(stock.getId(), stock));
            }
            quotes = prices.quotes(ids);
        }

        RosterPrices.Quote quote(int stockId) {
            return quotes.getOrDefault(stockId, new RosterPrices.Quote(null, null, null));
        }

        StockRef ref(int stockId, String ticker) {
            RosterPrices.Quote quote = quote(stockId);
            Stock stock = byId.get(stockId);
            return new StockRef(ticker, stock == null ? "" : stock.getName(), quote.price(), quote.return1m(), quote.return3m());
        }

        RosterStock rosterStock(League current, RosterSlot slot, Set<Integer> inReview) {
            StockRef ref = ref(slot.getStockId(), slot.getTicker());
            Stock stock = byId.get(slot.getStockId());
            boolean onTheWay = slot.getFromMonth() > RosterService.liveMonth(current);
            return new RosterStock(slot.getSpotId(), RosterSpots.labelFor(slot.getSpotId()), ref.ticker(), ref.name(),
                    stock == null ? "" : stock.getSector(), ref.price(), ref.return1m(), ref.return3m(),
                    onTheWay ? CallService.label(current, slot.getFromMonth()) : null, inReview.contains(slot.getStockId()));
        }
    }

    // Everything needed to show a set of trades to one viewer.
    private final class TradeBook {
        private final League current;
        private final Team mine;
        private final boolean canManage;
        private final MoveCalendar.Window window;
        private final Map<Long, Team> teams = new HashMap<>();
        private final Stocks info;

        TradeBook(League current, Collection<Trade> shown, Team mine, boolean canManage) {
            this.current = current;
            this.mine = mine;
            this.canManage = canManage;
            this.window = calendar.trades(current, settings.of(current.getId()).isReviewEnabled());
            league.seatedTeams(current.getId()).forEach(team -> teams.put(team.getId(), team));
            Set<Integer> ids = new HashSet<>();
            shown.forEach(trade -> trade.getItems().forEach(item -> {
                ids.add(item.getGiveStockId());
                ids.add(item.getGetStockId());
            }));
            this.info = new Stocks(ids);
        }

        TeamRef team(long teamId) {
            Team team = teams.get(teamId);
            return team == null ? new TeamRef(teamId, "Former team", "#8c9e94", false) : ref(team);
        }

        List<Swap> swaps(Trade trade) {
            return trade.getItems().stream().map(item -> new Swap(item.getSpotId(), RosterSpots.labelFor(item.getSpotId()),
                    info.ref(item.getGiveStockId(), item.getGiveTicker()),
                    info.ref(item.getGetStockId(), item.getGetTicker()))).toList();
        }

        List<TradeView> views(Stream<Trade> shown) {
            return shown.map(this::view).toList();
        }

        TradeView view(Trade trade) {
            boolean party = mine != null && trade.involvesTeam(mine.getId());
            boolean waiting = trade.getStatus() == TradeStatus.PROPOSED;
            Integer month = trade.getEffectiveMonth();
            if (month == null && waiting) {
                month = window.month();
            }
            return new TradeView(trade.getId(), trade.getStatus(), team(trade.getFromTeamId()), team(trade.getToTeamId()),
                    swaps(trade), party ? trade.getMessage() : null, party || canManage ? trade.getReason() : null,
                    trade.getCreatedAt(), trade.getExpiresAt(), trade.getDecidedAt(), trade.getReviewEndsAt(), month,
                    month == null ? null : CallService.label(current, month),
                    waiting && party && trade.getToTeamId() == mine.getId(),
                    waiting && party && trade.getFromTeamId() == mine.getId(),
                    canManage && !party && trade.getStatus() == TradeStatus.ACCEPTED);
        }
    }
}
