package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.repository.StockRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Monthly calls. A team sets long or short on each roster stock and one 2x pick for the month.
// A month's calls are set during the month before it and lock when that month starts. A player who
// never submits is carried over with last month's calls. Bots submit random calls on lock.
@Service
public class CallService {

    public static final String LONG = "LONG";
    public static final String SHORT = "SHORT";

    // The note on the sheet of a player who sent nothing before the month locked.
    static final String CARRIED_OVER = "Locked automatically (calls carried over)";

    private final LeagueService league;
    private final CallSheetRepository sheets;
    private final CallPickRepository calls;
    private final RosterService rosters;
    private final StockRepository stocks;
    private final DailyPriceRepository prices;
    private final PriceSnapshotRepository snapshots;
    private final RosterPrices returns;
    private final Clock clock;
    private final Random random;

    public CallService(LeagueService league, CallSheetRepository sheets, CallPickRepository calls,
                       RosterService rosters, StockRepository stocks, DailyPriceRepository prices,
                       PriceSnapshotRepository snapshots, RosterPrices returns, Clock clock, Random random) {
        this.league = league;
        this.returns = returns;
        this.snapshots = snapshots;
        this.sheets = sheets;
        this.calls = calls;
        this.rosters = rosters;
        this.stocks = stocks;
        this.prices = prices;
        this.clock = clock;
        this.random = random;
    }

    // The month whose calls are open right now, or -1 when none are.
    public static int upcomingMonth(League league) {
        return switch (league.getStatus()) {
            case PRESEASON -> 0;
            case IN_SEASON -> league.getCurrentMonth() + 1;
            default -> -1;
        };
    }

    public static boolean isOpen(League league, int month) {
        return month == upcomingMonth(league) && month < league.getSeasonMonths();
    }

    @Transactional
    public void lockMonth(int leagueId, int month) {
        League current = league.league(leagueId);
        LeagueRosters held = rosters.rosters(leagueId);
        for (Team team : league.seatedTeams(leagueId)) {
            List<String> tickers = tickersOf(held, team.getId(), month);
            CallSheet sheet = ensureSheet(team.getId(), month, held);
            if (team.isBot()) {
                String levered = tickers.isEmpty() ? null : tickers.get(random.nextInt(tickers.size()));
                applyPicks(team.getId(), month, randomCalls(tickers), levered);
                sheet.lockForMonth("Bot calls");
            } else if (!sheet.isSubmitted()) {
                ensureLevered(team.getId(), month, tickers);
                // Calls the player saved but never submitted still count; without any, last month's do.
                sheet.lockForMonth(sheet.isDraft() ? "Locked automatically (last saved calls)"
                        : CARRIED_OVER);
            } else {
                sheet.lockForMonth(sheet.getNote());
            }
        }
        league.log(leagueId, "LOCK", label(current, month) + " calls are locked");
    }

    @Transactional
    public CallSheetView save(int leagueId, String email, int month, Map<String, String> directions, String levered) {
        Team team = memberOrThrow(leagueId, email);
        // Held until the calls are saved, so a trade cannot change the roster in between.
        League current = rosters.lock(leagueId);
        if (!isOpen(current, month)) {
            throw new LeagueException(HttpStatus.CONFLICT, "Calls for this month are not open.");
        }
        LeagueRosters held = rosters.rosters(leagueId);
        List<String> tickers = tickersOf(held, team.getId(), month);
        CallSheet sheet = ensureSheet(team.getId(), month, held);
        if (sheet.isLocked()) {
            throw new LeagueException(HttpStatus.CONFLICT, "This month has started, so its calls are locked.");
        }
        Map<String, String> dirs = new HashMap<>();
        for (String ticker : tickers) {
            String dir = directions == null ? null : directions.get(ticker);
            if (dir == null || !(LONG.equals(dir) || SHORT.equals(dir))) {
                throw new LeagueException(HttpStatus.BAD_REQUEST, "Choose long or short for " + ticker + ".");
            }
            dirs.put(ticker, dir);
        }
        if (levered != null && !tickers.contains(levered)) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, levered + " is not on your roster.");
        }
        if (levered == null) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Pick exactly one stock for the 2x call.");
        }
        applyPicks(team.getId(), month, dirs, levered);
        sheet.confirm("Saved " + clock.instant());
        league.log(leagueId, "CALLS", team.getName() + " saved " + label(current, month) + " calls");
        return view(current, team, month, true);
    }

    // Confirms the calls as they stand. Saving already confirms them, so this only checks they are complete.
    @Transactional
    public CallSheetView submit(int leagueId, String email, int month) {
        Team team = memberOrThrow(leagueId, email);
        League current = rosters.lock(leagueId);
        if (!isOpen(current, month)) {
            throw new LeagueException(HttpStatus.CONFLICT, "Calls for this month are not open.");
        }
        CallSheet sheet = ensureSheet(team.getId(), month, rosters.rosters(leagueId));
        if (sheet.isLocked()) {
            throw new LeagueException(HttpStatus.CONFLICT, "This month has started, so its calls are locked.");
        }
        long levered = calls.findByTeamIdAndMonthIndex(team.getId(), month).stream().filter(CallPick::isLevered).count();
        if (levered != 1) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Pick exactly one stock for the 2x call.");
        }
        sheet.confirm("Submitted " + clock.instant());
        league.log(leagueId, "CALLS", team.getName() + " confirmed " + label(current, month) + " calls");
        return view(current, team, month, true);
    }

    // Keeps the calls as they stand on the player's screen without submitting them. The 2x pick may
    // still be missing. Not logged: the page saves after every change. Calls already submitted stay
    // submitted, with the change.
    @Transactional
    public CallSheetView saveDraft(int leagueId, String email, int month, Map<String, String> directions, String levered) {
        Team team = memberOrThrow(leagueId, email);
        League current = rosters.lock(leagueId);
        LeagueRosters held = rosters.rosters(leagueId);
        CallSheet sheet = openSheetOrThrow(current, team, month, held);
        List<String> tickers = tickersOf(held, team.getId(), month);
        Map<String, String> sent = directions == null ? Map.of() : directions;
        if (!sent.keySet().equals(new HashSet<>(tickers)) || levered != null && !tickers.contains(levered)) {
            throw new LeagueException(HttpStatus.CONFLICT, "Your " + label(current, month)
                    + " roster has changed since you opened this page, so here it is as it stands now.");
        }
        for (Map.Entry<String, String> call : sent.entrySet()) {
            if (!LONG.equals(call.getValue()) && !SHORT.equals(call.getValue())) {
                throw new LeagueException(HttpStatus.BAD_REQUEST, "Choose long or short for " + call.getKey() + ".");
            }
        }
        applyPicks(team.getId(), month, sent, levered);
        sheet.saveDraft(clock.instant());
        return view(current, team, month, true);
    }

    // Puts last month's calls and 2x pick into the open month, spot by spot: a stock that has arrived
    // since takes the call of the one it replaced.
    @Transactional
    public CallSheetView copyPrevious(int leagueId, String email, int month) {
        Team team = memberOrThrow(leagueId, email);
        League current = rosters.lock(leagueId);
        LeagueRosters held = rosters.rosters(leagueId);
        CallSheet sheet = openSheetOrThrow(current, team, month, held);
        if (month == 0) {
            throw new LeagueException(HttpStatus.CONFLICT, "This is the first month, so there are no earlier calls to copy.");
        }
        Carried before = carriedCalls(team.getId(), month, held);
        applyPicks(team.getId(), month, before.directions(), before.levered());
        sheet.saveDraft(clock.instant());
        return view(current, team, month, true);
    }

    private CallSheet openSheetOrThrow(League current, Team team, int month, LeagueRosters held) {
        if (!isOpen(current, month)) {
            throw new LeagueException(HttpStatus.CONFLICT, "Calls for this month are not open.");
        }
        CallSheet sheet = ensureSheet(team.getId(), month, held);
        if (sheet.isLocked()) {
            throw new LeagueException(HttpStatus.CONFLICT, "This month has started, so its calls are locked.");
        }
        return sheet;
    }

    // A month's calls are final, and open to everyone, once it has started.
    public static boolean hasLocked(League league, int month) {
        return month >= 0 && month < league.getSeasonMonths()
                && (month <= league.getCurrentMonth() || league.getStatus() == LeagueStatus.COMPLETE);
    }

    // Whether this viewer may see this team's calls: their own always, anyone's once the month locks.
    public static boolean canSee(League league, Team team, String viewerEmail, int month) {
        return isOwner(team, viewerEmail) || hasLocked(league, month);
    }

    static boolean isOwner(Team team, String viewerEmail) {
        return viewerEmail != null && viewerEmail.equalsIgnoreCase(team.getOwnerEmail());
    }

    // What a player sees for their own team, or what anyone sees for a team after its month has locked.
    public CallSheetView viewFor(int leagueId, String viewerEmail, long teamId, int month) {
        Team team = league.seatedTeams(leagueId).stream().filter(t -> t.getId() == teamId).findFirst()
                .orElseThrow(() -> new LeagueException(HttpStatus.NOT_FOUND, "No such team."));
        League current = league.league(leagueId);
        if (month < 0 || month >= current.getSeasonMonths()) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "There is no such month.");
        }
        if (!canSee(current, team, viewerEmail, month)) {
            throw new LeagueException(HttpStatus.FORBIDDEN, "These calls stay hidden until the month locks.");
        }
        return view(current, team, month, isOwner(team, viewerEmail));
    }

    public CallSheetView viewOwn(int leagueId, String email, int month) {
        Team team = memberOrThrow(leagueId, email);
        League current = league.league(leagueId);
        if (month < 0 || month >= current.getSeasonMonths()) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "There is no such month.");
        }
        return view(current, team, month, true);
    }

    // The tickers on a team's roster this month (see RosterService for other months).
    public List<String> rosterTickers(long teamId) {
        return rosterPicks(teamId).stream().map(RosterSlot::getTicker).toList();
    }

    public List<RosterSlot> rosterPicks(long teamId) {
        return rosters.current(teamId);
    }

    // Every owned stock in the league and who has it: this month's owner, or the new owner of a
    // stock that was picked up and only counts from a later month.
    public List<RosterSlot> owners(int leagueId) {
        return rosters.owned(leagueId);
    }

    // Writes the team's sheet for the open month as it stands today, so a roster change can then
    // move its calls across. Bots have no sheet until the month locks.
    @Transactional
    public void openSheet(League current, Team team, int month) {
        if (!team.isBot() && isOpen(current, month)) {
            ensureSheet(team.getId(), month, rosters.rosters(current.getId()));
        }
    }

    // A roster spot changed hands: the incoming stock takes over the outgoing one's call, long or
    // short and 2x, on a sheet that is still open. A sheet not written yet follows the spot by itself.
    @Transactional
    public void moveCall(long teamId, int month, String outTicker, String inTicker) {
        Optional<CallSheet> sheet = sheets.findByTeamIdAndMonthIndex(teamId, month);
        if (sheet.isEmpty()) {
            return;
        }
        if (sheet.get().isLocked()) {
            throw new IllegalStateException("Calls for month " + month + " are locked");
        }
        CallPick out = calls.findByTeamIdAndMonthIndex(teamId, month).stream()
                .filter(pick -> pick.getTicker().equals(outTicker)).findFirst().orElse(null);
        String direction = out == null ? LONG : out.getDirection();
        boolean levered = out != null && out.isLevered();
        if (out != null) {
            calls.delete(out);
            calls.flush();
        }
        calls.save(new CallPick(teamId, month, inTicker, direction, levered));
    }

    public List<CallPick> picksFor(long teamId, int month) {
        return calls.findByTeamIdAndMonthIndex(teamId, month);
    }

    // Month labels come from the season's first month in the league settings, e.g. "Dec 2026".
    public static String label(League league, int month) {
        String first = league.getFirstMonth();
        YearMonth start = first == null ? YearMonth.of(2026, 12) : YearMonth.parse(first);
        return start.plusMonths(month).format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.US));
    }

    // One label per month of the league's season.
    public static List<String> labels(League league) {
        List<String> out = new ArrayList<>();
        for (int m = 0; m < league.getSeasonMonths(); m++) {
            out.add(label(league, m));
        }
        return out;
    }

    private Team memberOrThrow(int leagueId, String email) {
        return league.teamOf(leagueId, email)
                .filter(t -> t.getStatus() == TeamStatus.ACCEPTED)
                .orElseThrow(() -> new LeagueException(HttpStatus.FORBIDDEN, "Only league members can set calls."));
    }

    private static List<String> tickersOf(LeagueRosters held, long teamId, int month) {
        return held.teamAt(teamId, month).stream().map(RosterSlot::getTicker).toList();
    }

    // Returns the team's sheet for the month, creating it if needed. A new sheet copies last month's
    // calls, or starts with long on every stock when there is no earlier month.
    private CallSheet ensureSheet(long teamId, int month, LeagueRosters held) {
        Optional<CallSheet> existing = sheets.findByTeamIdAndMonthIndex(teamId, month);
        if (existing.isPresent()) {
            return existing.get();
        }
        Carried carried = carriedCalls(teamId, month, held);
        applyPicks(teamId, month, carried.directions(), carried.levered());
        return sheets.save(new CallSheet(teamId, month, false, null));
    }

    private record Carried(Map<String, String> directions, String levered) {
    }

    // Last month's calls on this month's roster. Calls belong to the roster spot: a stock that has
    // just arrived takes the call of the one it replaced.
    private Carried carriedCalls(long teamId, int month, LeagueRosters held) {
        Map<String, CallPick> previous = new HashMap<>();
        for (CallPick pick : calls.findByTeamIdAndMonthIndex(teamId, month - 1)) {
            previous.put(pick.getTicker(), pick);
        }
        Map<Integer, CallPick> previousBySpot = new HashMap<>();
        for (RosterSlot slot : held.teamAt(teamId, month - 1)) {
            previousBySpot.put(slot.getSpotId(), previous.get(slot.getTicker()));
        }
        Map<String, String> dirs = new HashMap<>();
        String levered = null;
        for (RosterSlot slot : held.teamAt(teamId, month)) {
            CallPick before = previousBySpot.get(slot.getSpotId());
            dirs.put(slot.getTicker(), before == null ? LONG : before.getDirection());
            if (before != null && before.isLevered()) {
                levered = slot.getTicker();
            }
        }
        return new Carried(dirs, levered);
    }

    private void ensureLevered(long teamId, int month, List<String> tickers) {
        boolean any = calls.findByTeamIdAndMonthIndex(teamId, month).stream().anyMatch(CallPick::isLevered);
        if (!any && !tickers.isEmpty()) {
            applyPicks(teamId, month, currentDirections(teamId, month, tickers), tickers.get(0));
        }
    }

    private Map<String, String> currentDirections(long teamId, int month, List<String> tickers) {
        Map<String, String> dirs = new HashMap<>();
        for (String ticker : tickers) {
            dirs.put(ticker, LONG);
        }
        for (CallPick pick : calls.findByTeamIdAndMonthIndex(teamId, month)) {
            dirs.put(pick.getTicker(), pick.getDirection());
        }
        return dirs;
    }

    private Map<String, String> randomCalls(List<String> tickers) {
        Map<String, String> dirs = new HashMap<>();
        for (String ticker : tickers) {
            dirs.put(ticker, random.nextBoolean() ? LONG : SHORT);
        }
        return dirs;
    }

    // Writes the directions and the 2x pick for every roster stock, updating rows in place.
    private void applyPicks(long teamId, int month, Map<String, String> dirs, String levered) {
        Map<String, CallPick> existing = new HashMap<>();
        for (CallPick pick : calls.findByTeamIdAndMonthIndex(teamId, month)) {
            existing.put(pick.getTicker(), pick);
        }
        List<String> tickers = new ArrayList<>(dirs.keySet());
        if (levered == null && !existing.isEmpty()) {
            levered = existing.values().stream().filter(CallPick::isLevered).map(CallPick::getTicker).findFirst().orElse(null);
        }
        for (String ticker : tickers) {
            boolean isLevered = ticker.equals(levered);
            CallPick pick = existing.get(ticker);
            if (pick == null) {
                calls.save(new CallPick(teamId, month, ticker, dirs.get(ticker), isLevered));
            } else {
                pick.set(dirs.get(ticker), isLevered);
                calls.save(pick);
            }
        }
    }

    // The rows are the month's own roster in spot order, so a traded stock shows in the months it
    // counted for and no others. The open month shows the calls that would be carried over until the
    // player saves some.
    private CallSheetView view(League current, Team team, int month, boolean own) {
        Optional<CallSheet> sheet = sheets.findByTeamIdAndMonthIndex(team.getId(), month);
        LeagueRosters held = rosters.rosters(current.getId());
        List<RosterSlot> roster = held.teamAt(team.getId(), month);
        boolean open = isOpen(current, month);
        boolean locked = hasLocked(current, month) || sheet.map(CallSheet::isLocked).orElse(false);

        Map<String, String> directions = new HashMap<>();
        String leveredTicker = null;
        for (CallPick pick : calls.findByTeamIdAndMonthIndex(team.getId(), month)) {
            directions.put(pick.getTicker(), pick.getDirection());
            if (pick.isLevered()) {
                leveredTicker = pick.getTicker();
            }
        }
        if (open && sheet.isEmpty()) {
            Carried carried = carriedCalls(team.getId(), month, held);
            directions = carried.directions();
            leveredTicker = carried.levered();
        }

        Map<Integer, Stock> stockById = new HashMap<>();
        for (Stock stock : stocks.findAll()) {
            stockById.put(stock.getId(), stock);
        }
        Map<Integer, DailyPrice> latest = new HashMap<>();
        for (DailyPrice price : prices.findLatestForEachStock()) {
            latest.put(price.getStockId(), price);
        }
        Map<Integer, RosterPrices.Quote> recent = open
                ? returns.quotes(roster.stream().map(RosterSlot::getStockId).toList()) : Map.of();
        // Each stock's close at the start of this month (the previous month-end) and, once the month is
        // final, at its end, so finished months show the prices they were scored on.
        boolean finished = month < current.getCurrentMonth() || current.getStatus() == LeagueStatus.COMPLETE;
        Map<Integer, BigDecimal> startClose = new HashMap<>();
        Map<Integer, BigDecimal> endClose = new HashMap<>();
        if (current.getStatus() == LeagueStatus.IN_SEASON || current.getStatus() == LeagueStatus.COMPLETE) {
            for (PriceSnapshot snap : snapshots.findByLeagueId(current.getId())) {
                if (snap.effective() == null) continue;
                if (snap.getMonthIndex() == month - 1) startClose.put(snap.getStockId(), snap.effective());
                if (finished && snap.getMonthIndex() == month) endClose.put(snap.getStockId(), snap.effective());
            }
        }
        Map<Integer, String> before = new HashMap<>();
        for (RosterSlot slot : held.teamAt(team.getId(), month - 1)) {
            before.put(slot.getSpotId(), slot.getTicker());
        }

        List<CallRow> rows = new ArrayList<>();
        for (RosterSlot slot : roster) {
            Stock stock = stockById.get(slot.getStockId());
            DailyPrice price = latest.get(slot.getStockId());
            BigDecimal close = price == null ? null : price.getClosePrice();
            BigDecimal start = startClose.get(slot.getStockId());
            BigDecimal end = endClose.get(slot.getStockId());
            String direction = directions.get(slot.getTicker());
            boolean levered = slot.getTicker().equals(leveredTicker);
            Double returnPct = null;
            Double points = null;
            BigDecimal now = finished ? end : close;
            if (locked && start != null && now != null && start.signum() != 0) {
                double ret = now.doubleValue() / start.doubleValue() - 1;
                returnPct = ret * 100;
                points = direction == null ? null : Scoring.points(ret, direction, levered);
            }
            String previous = before.get(slot.getSpotId());
            RosterPrices.Quote quote = recent.get(slot.getStockId());
            rows.add(new CallRow(slot.getTicker(), stock == null ? "" : stock.getName(),
                    stock == null ? "" : stock.getSector(), direction, levered, close, start, end,
                    slot.getSpotId(), RosterSpots.labelFor(slot.getSpotId()), returnPct, points,
                    quote == null ? null : quote.return1m(),
                    month > 0 && previous != null && !previous.equals(slot.getTicker()) ? previous : null));
        }
        boolean submitted = sheet.map(CallSheet::isSubmitted).orElse(false);
        String note = sheet.map(CallSheet::getNote).orElse(null);
        SheetState state = locked ? SheetState.LOCKED : !open ? SheetState.NOT_OPEN : submitted ? SheetState.SUBMITTED
                : sheet.map(CallSheet::isDraft).orElse(false) ? SheetState.DRAFT : SheetState.UNTOUCHED;
        return new CallSheetView(month, label(current, month), own && open && !locked,
                submitted, note, leveredTicker, rows, locked, state,
                locked && note != null && note.toLowerCase(Locale.US).contains("carried over"),
                sheet.map(CallSheet::savedAt).orElse(null), MoveCalendar.locksAt(current, month), finished);
    }

    // Where a month's sheet stands. UNTOUCHED: open, and last month's calls will be carried over
    // unless the player changes something. DRAFT: saved but not submitted.
    public enum SheetState { NOT_OPEN, UNTOUCHED, DRAFT, SUBMITTED, LOCKED }

    // direction is null when the team made no call on the stock. returnPct (in percent) and points are
    // filled in for months that have started: at the month's closing prices once it is finished, and at
    // the latest close while it is live. return1m is there for the open month, to help choose. replaces
    // is the stock that held the spot the month before, when it was traded or dropped.
    public record CallRow(String ticker, String name, String sector, String direction, boolean levered, BigDecimal price,
                          BigDecimal startPrice, BigDecimal endPrice, int spot, String spotLabel, Double returnPct,
                          Double points, Double return1m, String replaces) {
    }

    // carriedOver is true for a locked month whose calls came from the month before. locksAt is when
    // the month starts in New York; finished says its points are final.
    public record CallSheetView(int month, String label, boolean editable, boolean submitted, String note,
                                String levered, List<CallRow> picks, boolean locked, SheetState state,
                                boolean carriedOver, Instant savedAt, Instant locksAt, boolean finished) {
    }
}
