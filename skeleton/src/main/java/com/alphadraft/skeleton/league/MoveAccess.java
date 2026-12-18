package com.alphadraft.skeleton.league;

import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

// Who may see a league's trades, make moves in it, and review trades or change the trade settings.
@Component
public class MoveAccess {

    private final LeagueService league;

    public MoveAccess(LeagueService league) {
        this.league = league;
    }

    // The one place that decides who manages a league here. Today that is the site admin.
    public boolean canManage(int leagueId, Authentication caller) {
        return caller.getAuthorities().stream().anyMatch(role -> "ROLE_ADMIN".equals(role.getAuthority()));
    }

    public void requireManager(int leagueId, Authentication caller) {
        if (!canManage(leagueId, caller)) {
            throw new LeagueException(HttpStatus.FORBIDDEN, "Only the commissioner can do that.");
        }
    }

    public Optional<Team> teamOf(int leagueId, Authentication caller) {
        league.league(leagueId); // an unknown league is a 404, not "not a member"
        return league.teamOf(leagueId, caller.getName()).filter(team -> team.getStatus() == TeamStatus.ACCEPTED);
    }

    public Team requireTeam(int leagueId, Authentication caller) {
        return teamOf(leagueId, caller).orElseThrow(() ->
                new LeagueException(HttpStatus.FORBIDDEN, "Only league members can do that."));
    }

    // Members see the league's moves; so does whoever manages it, even without a team. The team is
    // empty for a manager who does not play.
    public Optional<Team> requireViewer(int leagueId, Authentication caller) {
        Optional<Team> team = teamOf(leagueId, caller);
        if (team.isEmpty() && !canManage(leagueId, caller)) {
            throw new LeagueException(HttpStatus.FORBIDDEN, "Only league members can see trades and roster moves.");
        }
        return team;
    }
}
