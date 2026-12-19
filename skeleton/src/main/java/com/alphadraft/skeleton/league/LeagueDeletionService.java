package com.alphadraft.skeleton.league;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Deletes one league and everything it built: teams, draft, calls, prices and history. Other leagues
// and the stock pool are untouched, and trophies already won stay on the winners' profiles.
// This cannot be undone.
@Service
public class LeagueDeletionService {

    private final LeagueService league;
    private final LeagueRepository leagues;
    private final CallPickRepository callPicks;
    private final CallSheetRepository callSheets;
    private final PriceSnapshotRepository snapshots;
    private final DraftPickRepository draftPicks;
    private final TeamRepository teams;
    private final LeagueAuditRepository audit;
    private final RosterData rosterData;
    private final DraftQueueRepository draftQueues;
    private final AutodraftTeamRepository autodraft;
    private final LeagueMessageRepository messages;

    public LeagueDeletionService(LeagueService league, LeagueRepository leagues, CallPickRepository callPicks,
                                 CallSheetRepository callSheets, PriceSnapshotRepository snapshots,
                                 DraftPickRepository draftPicks, TeamRepository teams, LeagueAuditRepository audit,
                                 RosterData rosterData,
                                 DraftQueueRepository draftQueues, AutodraftTeamRepository autodraft,
                                 LeagueMessageRepository messages) {
        this.league = league;
        this.leagues = leagues;
        this.callPicks = callPicks;
        this.callSheets = callSheets;
        this.snapshots = snapshots;
        this.draftPicks = draftPicks;
        this.teams = teams;
        this.audit = audit;
        this.rosterData = rosterData;
        this.draftQueues = draftQueues;
        this.autodraft = autodraft;
        this.messages = messages;
    }

    // The admin must type the league's current name exactly, so a stray click cannot wipe it.
    @Transactional
    public void delete(int leagueId, String confirmName) {
        League current = league.league(leagueId);
        if (confirmName == null || !confirmName.trim().equals(current.getName())) {
            throw new LeagueException(HttpStatus.BAD_REQUEST,
                    "To delete the league, type its name exactly: " + current.getName());
        }
        List<Long> teamIds = teams.findByLeagueId(leagueId).stream().map(Team::getId).toList();
        if (!teamIds.isEmpty()) {
            callPicks.deleteByTeamIdIn(teamIds);
            callSheets.deleteByTeamIdIn(teamIds);
        }
        rosterData.deleteLeague(leagueId);
        snapshots.deleteByLeagueId(leagueId);
        draftPicks.deleteByLeagueId(leagueId);
        draftQueues.deleteByLeagueId(leagueId);
        autodraft.deleteByLeagueId(leagueId);
        messages.deleteByLeagueId(leagueId);
        teams.deleteByLeagueId(leagueId);
        audit.deleteByLeagueId(leagueId);
        leagues.delete(current);
    }
}
