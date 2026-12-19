package com.alphadraft.skeleton.league;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

// Who may run a league: its commissioner, or the site admin. The one check behind every endpoint
// under /leagues/{id}/manage and the canManage flag the frontend reads.
@Component
public class LeagueAccess {

    private final LeagueService league;

    public LeagueAccess(LeagueService league) {
        this.league = league;
    }

    public static boolean isSiteAdmin(Authentication caller) {
        return caller != null && caller.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    public static boolean canManage(League league, Authentication caller) {
        return caller != null && (isSiteAdmin(caller) || league.isRunBy(caller.getName()));
    }

    // The league, if the caller runs it. 404 when there is no such league, 403 for anyone else.
    public League requireManager(int leagueId, Authentication caller) {
        League current = league.league(leagueId);
        if (!canManage(current, caller)) {
            throw new LeagueException(HttpStatus.FORBIDDEN, "Only the commissioner can do that.");
        }
        return current;
    }
}
