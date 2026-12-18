package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.StockRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The snake draft for one league: start it, let bots pick on their turn, take a player's pick when it is their turn,
// and pick for a player whose timer runs out or who has autodraft on. A pick made for a player comes
// from their queue (DraftQueueService) when it can. Each round a team picks one stock from that round's
// sector group, and no ticker can be picked twice.
@Service
public class DraftService {

    private final LeagueService league;
    private final TeamRepository teams;
    private final DraftPickRepository picks;
    private final StockRepository stocks;
    private final DraftQueueService queues;
    private final AutodraftTeamRepository autodraft;
    private final LeagueNotifications notifications;
    private final Clock clock;
    private final Random random;

    public DraftService(LeagueService league, TeamRepository teams, DraftPickRepository picks,
                        StockRepository stocks, DraftQueueService queues, AutodraftTeamRepository autodraft,
                        LeagueNotifications notifications, Clock clock, Random random) {
        this.league = league;
        this.teams = teams;
        this.picks = picks;
        this.stocks = stocks;
        this.queues = queues;
        this.autodraft = autodraft;
        this.notifications = notifications;
        this.clock = clock;
        this.random = random;
    }

    public List<DraftPick> board(int leagueId) {
        return picks.findByLeagueIdOrderByOverallAsc(leagueId);
    }

    // Everything that changes a draft locks its league first, so a player cannot join while the draft
    // starts, the draft cannot start twice, and a pick cannot cross with the timer running out.
    @Transactional
    public void startDraft(int leagueId) {
        League current = league.leagueForUpdate(leagueId);
        LeagueService.requireStatus(current, LeagueStatus.REGISTRATION,
                "The draft has already started, or the league is not open.");
        List<Team> accepted = teams.findByLeagueIdAndStatusIn(leagueId, List.of(TeamStatus.ACCEPTED));
        if (accepted.isEmpty()) {
            throw new LeagueException(HttpStatus.CONFLICT, "Accept at least one player before the draft.");
        }
        if (accepted.size() > current.getLeagueSize()) {
            throw new LeagueException(HttpStatus.CONFLICT, "More players are accepted than the league has places for.");
        }

        List<Team> all = new ArrayList<>(accepted);
        int bots = current.getLeagueSize() - accepted.size();
        for (int i = 0; i < bots; i++) {
            BotTeams.Identity identity = BotTeams.BOTS.get(i);
            all.add(teams.save(new Team(leagueId, identity.name(), identity.color(), null, TeamStatus.BOT, true, clock.instant())));
        }

        List<Long> order = new ArrayList<>(all.stream().map(Team::getId).toList());
        Collections.shuffle(order, random);
        for (SnakeDraft.Slot slot : SnakeDraft.order(order, RosterSpots.ALL.size())) {
            picks.save(new DraftPick(leagueId, slot.overall(), slot.round(), slot.teamId(), slot.spotId()));
        }

        current.setStatus(LeagueStatus.DRAFTING);
        league.log(leagueId, "DRAFT", "Draft started with " + accepted.size() + " players and " + bots
                + " bots, in snake order");
        notifications.draftStarted(current.getName(), accepted);
        advanceBots(leagueId);
    }

    @Transactional
    public void pick(int leagueId, String email, String ticker) {
        League current = league.leagueForUpdate(leagueId);
        if (current.getStatus() != LeagueStatus.DRAFTING) {
            throw new LeagueException(HttpStatus.CONFLICT, "The draft is not running.");
        }
        Team team = league.teamOf(leagueId, email)
                .filter(t -> t.getStatus() == TeamStatus.ACCEPTED)
                .orElseThrow(() -> new LeagueException(HttpStatus.FORBIDDEN, "Only accepted players can draft."));
        DraftPick turn = nextPick(leagueId).orElseThrow(() -> new LeagueException(HttpStatus.CONFLICT, "The draft is over."));
        if (turn.getTeamId() != team.getId()) {
            throw new LeagueException(HttpStatus.CONFLICT, "It is not your pick.");
        }
        Stock stock = findStock(ticker);
        if (RosterSpots.spotForSector(stock.getSector()) != turn.getSpotId()) {
            throw new LeagueException(HttpStatus.BAD_REQUEST,
                    stock.getTicker() + " is not eligible for this round (" + RosterSpots.labelFor(turn.getSpotId()) + ").");
        }
        if (takenStockIds(leagueId).contains(stock.getId())) {
            throw new LeagueException(HttpStatus.CONFLICT, stock.getTicker() + " is already drafted.");
        }
        record(turn, stock, stocks.findAll());
        league.log(leagueId, "PICK", team.getName() + " drafted " + stock.getTicker() + " in round " + turn.getRound());
        advanceBots(leagueId);
    }

    // Called on a schedule: if a player's timer has run out, pick for them and carry on.
    @Transactional
    public boolean autoPickExpired(int leagueId) {
        if (league.league(leagueId).getStatus() != LeagueStatus.DRAFTING) {
            return false;
        }
        League current = league.leagueForUpdate(leagueId);
        if (current.getStatus() != LeagueStatus.DRAFTING) {
            return false;
        }
        Optional<DraftPick> turn = nextPick(leagueId);
        if (turn.isEmpty() || turn.get().getDeadline() == null || clock.instant().isBefore(turn.get().getDeadline())) {
            return false;
        }
        Team team = teams.findById(turn.get().getTeamId()).orElseThrow();
        Choice choice = choose(turn.get(), team);
        league.log(leagueId, "PICK", "Timer ran out: " + choice.ticker() + " drafted for " + team.getName()
                + " in round " + turn.get().getRound() + (choice.queued() ? " (queue)" : ""));
        notifications.autoPicked(current.getName(), team, choice.ticker());
        advanceBots(leagueId);
        return true;
    }

    // Autodraft makes a player's picks the moment they come on the clock, starting with the one they are
    // on now. It can be set before the draft too, by a player who cannot be there. Returns the setting.
    @Transactional
    public boolean setAutodraft(int leagueId, String email, boolean enabled) {
        League current = league.leagueForUpdate(leagueId);
        Team team = queues.member(leagueId, email);
        DraftQueueService.requireDraftAhead(current);
        if (enabled == autodraft.existsById(team.getId())) {
            return enabled;
        }
        if (!enabled) {
            autodraft.deleteById(team.getId());
            return false;
        }
        autodraft.save(new AutodraftTeam(team.getId(), leagueId));
        if (current.getStatus() == LeagueStatus.DRAFTING) {
            advanceBots(leagueId);
        }
        return true;
    }

    public boolean isAutodrafting(Team team) {
        return autodraft.existsById(team.getId());
    }

    // Bots, and players with autodraft on, pick until someone has to choose or the draft is over.
    @Transactional
    public void advanceBots(int leagueId) {
        while (true) {
            Optional<DraftPick> next = nextPick(leagueId);
            if (next.isEmpty()) {
                completeDraft(leagueId);
                return;
            }
            Team team = teams.findById(next.get().getTeamId()).orElseThrow();
            if (!team.isBot() && !isAutodrafting(team)) {
                startClock(next.get(), team);
                return;
            }
            Choice choice = choose(next.get(), team);
            league.log(leagueId, "PICK", team.getName() + (team.isBot() ? " (bot)" : "") + " drafted " + choice.ticker()
                    + " in round " + next.get().getRound() + (team.isBot() ? "" : " (autodraft)"));
        }
    }

    // A player's turn starts the timer and tells them it is their pick.
    private void startClock(DraftPick pick, Team team) {
        if (pick.getDeadline() == null) {
            League current = league.league(pick.getLeagueId());
            int seconds = current.getPickSeconds();
            pick.setDeadline(clock.instant().plusSeconds(seconds));
            picks.save(pick);
            notifications.yourPick(current.getName(), team, RosterSpots.labelFor(pick.getSpotId()), seconds, pick.getId());
        }
    }

    // What was picked for a team, and whether it came from the player's queue.
    private record Choice(String ticker, boolean queued) {
    }

    // Picks the first queued stock that fits the pick's spot and is still free, or a random one when there
    // is none, then records it.
    private Choice choose(DraftPick pick, Team team) {
        Set<Integer> taken = takenStockIds(pick.getLeagueId());
        List<Stock> pool = stocks.findAll();
        List<Stock> eligible = pool.stream()
                .filter(s -> RosterSpots.spotForSector(s.getSector()) == pick.getSpotId())
                .filter(s -> !taken.contains(s.getId()))
                .toList();
        if (eligible.isEmpty()) {
            throw new IllegalStateException("No stock is left for spot " + pick.getSpotId());
        }
        Optional<Stock> favourite = team.isBot() ? Optional.empty() : queues.favourite(team.getId(), eligible);
        Stock choice = favourite.orElseGet(() -> eligible.get(random.nextInt(eligible.size())));
        record(pick, choice, pool);
        return new Choice(choice.getTicker(), favourite.isPresent());
    }

    private void record(DraftPick pick, Stock stock, List<Stock> pool) {
        pick.make(stock.getId(), stock.getTicker(), clock.instant());
        picks.save(pick);
        queues.picked(pick, pool);
    }

    private void completeDraft(int leagueId) {
        League current = league.league(leagueId);
        current.setStatus(LeagueStatus.PRESEASON);
        current.setCurrentMonth(-1);
        league.log(leagueId, "DRAFT", "Draft complete. Calls for the first month are open.");
    }

    private Optional<DraftPick> nextPick(int leagueId) {
        return picks.findFirstByLeagueIdAndStockIdIsNullOrderByOverallAsc(leagueId);
    }

    // Stocks already drafted in this league. Other leagues draft from the same pool independently.
    private Set<Integer> takenStockIds(int leagueId) {
        Set<Integer> taken = new HashSet<>();
        for (DraftPick pick : picks.findByLeagueIdOrderByOverallAsc(leagueId)) {
            if (pick.getStockId() != null) {
                taken.add(pick.getStockId());
            }
        }
        return taken;
    }

    private Stock findStock(String ticker) {
        String wanted = ticker == null ? "" : ticker.trim();
        return stocks.findAll().stream()
                .filter(s -> s.getTicker().equalsIgnoreCase(wanted))
                .findFirst()
                .orElseThrow(() -> new LeagueException(HttpStatus.BAD_REQUEST, "Unknown ticker: " + wanted));
    }
}
