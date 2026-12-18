package com.alphadraft.skeleton.league;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Who holds which stock in which month. Rosters start as the draft left them; trades and pickups
// change them from a later month on, and a month that has started never changes.
@Service
public class RosterService {

    // One spot changing hands: the team gives up one stock and gets another in the same spot.
    public record Change(long teamId, int outStockId, int inStockId, String inTicker) {
    }

    private final RosterSlotRepository slots;
    private final DraftPickRepository draftPicks;
    private final LeagueRepository leagues;
    private final TeamRepository teams;
    private final EntityManager entities;

    public RosterService(RosterSlotRepository slots, DraftPickRepository draftPicks, LeagueRepository leagues,
                         TeamRepository teams, EntityManager entities) {
        this.slots = slots;
        this.draftPicks = draftPicks;
        this.leagues = leagues;
        this.teams = teams;
        this.entities = entities;
    }

    // Holds the league until the transaction ends, so two people cannot take the same stock and a
    // move cannot slip in while a month is being closed. Also re-reads the league, since it may have
    // moved on while this request waited.
    @Transactional(propagation = Propagation.MANDATORY)
    public League lock(int leagueId) {
        League league = leagues.findById(leagueId)
                .orElseThrow(() -> new LeagueException(HttpStatus.NOT_FOUND, "There is no such league."));
        entities.flush();
        entities.refresh(league, LockModeType.PESSIMISTIC_WRITE);
        return league;
    }

    // Until a league's rosters are stored (during the draft, or on a league from before rosters were),
    // the draft board is the roster.
    public LeagueRosters rosters(int leagueId) {
        List<RosterSlot> stored = slots.findByLeagueIdOrderByIdAsc(leagueId);
        return new LeagueRosters(stored.isEmpty() ? fromDraft(leagueId) : stored);
    }

    // A team's roster for the live month; before the season, the one it will start with.
    public List<RosterSlot> current(long teamId) {
        Team team = teams.findById(teamId).orElse(null);
        if (team == null) {
            return List.of();
        }
        int month = leagues.findById(team.getLeagueId()).map(RosterService::liveMonth).orElse(0);
        return rosters(team.getLeagueId()).teamAt(teamId, month);
    }

    // Every owned stock once: this month's rosters, then stocks already on the way to a team.
    public List<RosterSlot> owned(int leagueId) {
        int month = leagues.findById(leagueId).map(RosterService::liveMonth).orElse(0);
        LeagueRosters rosters = rosters(leagueId);
        Map<Integer, RosterSlot> byStock = new LinkedHashMap<>();
        rosters.at(month).forEach(slot -> byStock.put(slot.getStockId(), slot));
        rosters.held().forEach(slot -> byStock.putIfAbsent(slot.getStockId(), slot));
        return new ArrayList<>(byStock.values());
    }

    public static int liveMonth(League league) {
        return Math.max(0, league.getCurrentMonth());
    }

    // Copies the finished draft into the roster table, once. Safe to call again at any time.
    @Transactional
    public boolean storeDraftedRosters(int leagueId) {
        League league = lock(leagueId);
        boolean drafted = league.getStatus() == LeagueStatus.PRESEASON || league.getStatus() == LeagueStatus.IN_SEASON
                || league.getStatus() == LeagueStatus.COMPLETE;
        if (!drafted || slots.existsByLeagueId(leagueId)) {
            return false;
        }
        slots.saveAllAndFlush(fromDraft(leagueId));
        return true;
    }

    // Swaps stocks from fromMonth on. The caller holds the league's lock and has checked the rules;
    // what is checked again here protects months that have started and one-owner-per-stock.
    @Transactional(propagation = Propagation.MANDATORY)
    public void change(League league, int fromMonth, List<Change> changes) {
        int open = CallService.upcomingMonth(league);
        if (open < 0 || fromMonth < open) {
            throw new IllegalStateException("Rosters for month " + fromMonth + " can no longer change");
        }
        storeDraftedRosters(league.getId());
        LeagueRosters before = rosters(league.getId());
        List<RosterSlot> incoming = new ArrayList<>();
        for (Change change : changes) {
            RosterSlot out = before.holderOf(change.outStockId())
                    .filter(slot -> slot.getTeamId() == change.teamId())
                    .orElseThrow(() -> new LeagueException(HttpStatus.CONFLICT,
                            "That stock has changed hands. Refresh and try again."));
            if (out.getFromMonth() > fromMonth) {
                throw new IllegalStateException(out.getTicker() + " only arrives in month " + out.getFromMonth());
            }
            if (out.getFromMonth() == fromMonth) {
                slots.delete(out); // it never counted for this team
            } else {
                out.endAfter(fromMonth - 1);
                slots.save(out);
            }
            incoming.add(new RosterSlot(league.getId(), change.teamId(), out.getSpotId(), change.inStockId(),
                    change.inTicker(), fromMonth));
        }
        slots.flush(); // the old rows must be out of the way before the new ones go in
        LeagueRosters after = rosters(league.getId());
        for (RosterSlot slot : incoming) {
            if (after.holderOf(slot.getStockId()).isPresent()) {
                throw new LeagueException(HttpStatus.CONFLICT, slot.getTicker() + " is already on a roster.");
            }
        }
        slots.saveAllAndFlush(incoming);
    }

    private List<RosterSlot> fromDraft(int leagueId) {
        return draftPicks.findByLeagueIdOrderByOverallAsc(leagueId).stream()
                .filter(pick -> pick.getStockId() != null)
                .map(pick -> new RosterSlot(leagueId, pick.getTeamId(), pick.getSpotId(), pick.getStockId(),
                        pick.getTicker(), 0))
                .toList();
    }
}
