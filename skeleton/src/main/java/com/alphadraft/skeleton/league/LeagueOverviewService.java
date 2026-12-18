package com.alphadraft.skeleton.league;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The facts behind each "My leagues" card's next step: the draft clock, calls still owed, your rank,
// and players waiting for the commissioner. Kept apart from the league list, which every page loads
// and which must stay cheap.
@Service
public class LeagueOverviewService {

    // Fields that don't apply to the league's phase are null. callsDueBy is the last day to set calls
    // for callsMonth; rank and points count finished months only, and rank is null before the first one.
    public record Overview(int leagueId, Instant draftAt, boolean myTurn, String onTheClock, Instant onTheClockUntil,
                           Integer callsMonth, String callsLabel, Boolean callsSubmitted, LocalDate callsDueBy,
                           Integer rank, Integer teamCount, Double points, Double livePoints, int pendingRequests) {
    }

    private final LeagueService league;
    private final SeasonService season;
    private final DraftPickRepository picks;
    private final CallSheetRepository sheets;

    public LeagueOverviewService(LeagueService league, SeasonService season, DraftPickRepository picks,
                                 CallSheetRepository sheets) {
        this.league = league;
        this.season = season;
        this.picks = picks;
        this.sheets = sheets;
    }

    @Transactional(readOnly = true)
    public List<Overview> forPlayer(String email) {
        List<Overview> out = new ArrayList<>();
        for (Team mine : league.teamsOwnedBy(email)) {
            if (mine.getStatus() == TeamStatus.ACCEPTED) {
                out.add(overview(league.league(mine.getLeagueId()), mine, email));
            }
        }
        return out;
    }

    private Overview overview(League current, Team mine, String email) {
        int id = current.getId();
        boolean myTurn = false;
        String onTheClock = null;
        Instant until = null;
        if (current.getStatus() == LeagueStatus.DRAFTING) {
            DraftPick turn = picks.findFirstByLeagueIdAndStockIdIsNullOrderByOverallAsc(id).orElse(null);
            if (turn != null) {
                myTurn = turn.getTeamId() == mine.getId();
                onTheClock = league.findTeam(id, turn.getTeamId()).getName();
                until = turn.getDeadline();
            }
        }

        Integer callsMonth = null;
        String callsLabel = null;
        Boolean submitted = null;
        LocalDate dueBy = null;
        int upcoming = CallService.upcomingMonth(current);
        if (upcoming >= 0 && CallService.isOpen(current, upcoming)) {
            callsMonth = upcoming;
            callsLabel = CallService.label(current, upcoming);
            submitted = sheets.findByTeamIdAndMonthIndex(mine.getId(), upcoming).map(CallSheet::isSubmitted).orElse(false);
            if (current.getFirstMonth() != null) {
                dueBy = LeagueService.parseMonth(current.getFirstMonth()).plusMonths(upcoming).atDay(1).minusDays(1);
            }
        }

        Integer rank = null;
        Integer teamCount = null;
        Double points = null;
        Double live = null;
        if (current.getStatus() == LeagueStatus.IN_SEASON || current.getStatus() == LeagueStatus.COMPLETE) {
            List<SeasonService.StandingRow> table = season.standings(id);
            teamCount = table.size();
            for (SeasonService.StandingRow row : table) {
                if (row.teamId() == mine.getId()) {
                    rank = row.monthly().isEmpty() ? null : row.rank();
                    points = row.total();
                    live = row.live();
                }
            }
        }

        boolean waiting = current.isRunBy(email) && current.getStatus() == LeagueStatus.REGISTRATION;
        int pending = waiting ? league.teamsWithStatus(id, TeamStatus.PENDING).size() : 0;
        return new Overview(id, current.getDraftAt(), myTurn, onTheClock, until, callsMonth, callsLabel, submitted, dueBy,
                rank, teamCount, points, live, pending);
    }
}
