package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.repository.StockRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Each team's private list of stocks to draft, best first. It is used when a player's timer runs out or
// autodraft picks for them. A stock leaves every queue in the league once it is drafted, and a team's
// other stocks for a spot leave its queue once that spot is filled.
@Service
public class DraftQueueService {

    static final int MAX_LENGTH = 100;

    // dropped lists the tickers that were sent but not kept, because they can no longer be drafted.
    public record Queue(List<String> tickers, List<String> dropped) {
    }

    private final LeagueService league;
    private final DraftQueueRepository queues;
    private final DraftPickRepository picks;
    private final StockRepository stocks;

    public DraftQueueService(LeagueService league, DraftQueueRepository queues, DraftPickRepository picks,
                             StockRepository stocks) {
        this.league = league;
        this.queues = queues;
        this.picks = picks;
        this.stocks = stocks;
    }

    public Queue view(int leagueId, String email) {
        league.league(leagueId);
        return new Queue(tickers(member(leagueId, email).getId()), List.of());
    }

    // Replaces the whole queue. Works from the moment a player is in the league until the draft is over.
    @Transactional
    public Queue replace(int leagueId, String email, List<String> wanted) {
        // Locked, so the list cannot be saved halfway through a pick that removes stocks from it.
        League current = league.leagueForUpdate(leagueId);
        Team team = member(leagueId, email);
        requireDraftAhead(current);
        if (wanted == null) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Send the tickers for your queue.");
        }
        Map<String, Stock> byTicker = stocks.findAll().stream()
                .collect(Collectors.toMap(s -> s.getTicker().toUpperCase(Locale.ROOT), s -> s, (a, b) -> a));
        Set<Integer> taken = new HashSet<>();
        Set<Integer> filledSpots = new HashSet<>();
        for (DraftPick pick : picks.findByLeagueIdOrderByOverallAsc(leagueId)) {
            if (pick.getStockId() != null) {
                taken.add(pick.getStockId());
                if (pick.getTeamId() == team.getId()) {
                    filledSpots.add(pick.getSpotId());
                }
            }
        }
        List<DraftQueueEntry> rows = new ArrayList<>();
        List<String> kept = new ArrayList<>();
        List<String> dropped = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (String ticker : wanted) {
            String name = ticker == null ? "" : ticker.trim();
            Stock stock = byTicker.get(name.toUpperCase(Locale.ROOT));
            if (stock == null) {
                throw new LeagueException(HttpStatus.BAD_REQUEST, "Unknown ticker: " + name);
            }
            if (!seen.add(stock.getId())) {
                continue;
            }
            if (taken.contains(stock.getId()) || filledSpots.contains(RosterSpots.spotForSector(stock.getSector()))) {
                dropped.add(stock.getTicker());
                continue;
            }
            rows.add(new DraftQueueEntry(leagueId, team.getId(), rows.size(), stock.getId()));
            kept.add(stock.getTicker());
        }
        if (rows.size() > MAX_LENGTH) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "A queue holds up to " + MAX_LENGTH + " stocks.");
        }
        queues.clear(team.getId());
        queues.saveAll(rows);
        return new Queue(kept, dropped);
    }

    // The team's favourite among these stocks, if any of them is in its queue.
    Optional<Stock> favourite(long teamId, List<Stock> eligible) {
        Map<Integer, Stock> byId = new HashMap<>();
        eligible.forEach(stock -> byId.put(stock.getId(), stock));
        return queues.findByTeamIdOrderByPositionAsc(teamId).stream()
                .map(entry -> byId.get(entry.getStockId()))
                .filter(stock -> stock != null)
                .findFirst();
    }

    // Call when a pick is made. pool is every stock, to find the ones for the spot that is now filled.
    void picked(DraftPick pick, List<Stock> pool) {
        queues.removeFromLeague(pick.getLeagueId(), pick.getStockId());
        List<Integer> sameSpot = pool.stream()
                .filter(stock -> RosterSpots.spotForSector(stock.getSector()) == pick.getSpotId())
                .map(Stock::getId).toList();
        if (!sameSpot.isEmpty()) {
            queues.removeFromTeam(pick.getTeamId(), sameSpot);
        }
    }

    // The player's own team. Queues and autodraft are for players who are in the league.
    Team member(int leagueId, String email) {
        return league.teamOf(leagueId, email)
                .filter(team -> team.getStatus() == TeamStatus.ACCEPTED)
                .orElseThrow(() -> new LeagueException(HttpStatus.FORBIDDEN, "Only players in this league have a draft queue."));
    }

    static void requireDraftAhead(League current) {
        if (current.getStatus() != LeagueStatus.REGISTRATION && current.getStatus() != LeagueStatus.DRAFTING) {
            throw new LeagueException(HttpStatus.CONFLICT, "The draft is over.");
        }
    }

    private List<String> tickers(long teamId) {
        List<DraftQueueEntry> entries = queues.findByTeamIdOrderByPositionAsc(teamId);
        if (entries.isEmpty()) {
            return List.of();
        }
        Map<Integer, String> names = stocks.findAll().stream().collect(Collectors.toMap(Stock::getId, Stock::getTicker));
        // A stock an admin has deleted from the pool is left out.
        return entries.stream().map(entry -> names.get(entry.getStockId())).filter(name -> name != null).toList();
    }
}
