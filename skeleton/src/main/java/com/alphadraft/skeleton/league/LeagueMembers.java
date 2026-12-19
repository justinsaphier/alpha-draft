package com.alphadraft.skeleton.league;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

// Who may read a league's activity and chat: its players, and whoever manages it (the site admin may
// have no team there).
@Component
public class LeagueMembers {

    // team is null for a manager who does not play.
    public record Member(League league, Team team, boolean manager) {

        boolean isTeam(long teamId) {
            return team != null && team.getId() == teamId;
        }
    }

    private final LeagueService league;

    public LeagueMembers(LeagueService league) {
        this.league = league;
    }

    public Member require(int leagueId, Authentication caller) {
        League current = league.league(leagueId);
        Team team = league.teamOf(leagueId, caller.getName())
                .filter(mine -> mine.getStatus() == TeamStatus.ACCEPTED).orElse(null);
        boolean manager = LeagueAccess.canManage(current, caller);
        if (team == null && !manager) {
            throw new LeagueException(HttpStatus.FORBIDDEN, "Only this league's players can see its activity and chat.");
        }
        return new Member(current, team, manager);
    }
}
