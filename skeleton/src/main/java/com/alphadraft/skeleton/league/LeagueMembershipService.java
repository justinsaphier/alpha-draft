package com.alphadraft.skeleton.league;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// What happens to a team after it joins: renamed, recoloured, leaving, removed by the commissioner,
// or handed the commissioner's job.
@Service
public class LeagueMembershipService {

    private final LeagueService league;
    private final TeamRepository teams;
    private final LeagueMessageRepository messages;

    public LeagueMembershipService(LeagueService league, TeamRepository teams, LeagueMessageRepository messages) {
        this.league = league;
        this.teams = teams;
        this.messages = messages;
    }

    // Name and colour can change until the season is over; after that the final table is history.
    @Transactional
    public Team updateOwnTeam(int leagueId, String email, String name, String color) {
        League current = league.leagueForUpdate(leagueId);
        Team team = league.teamOf(leagueId, email).filter(t -> t.getStatus() == TeamStatus.ACCEPTED)
                .orElseThrow(() -> new LeagueException(HttpStatus.FORBIDDEN, "You don't have a team in this league."));
        if (current.getStatus() == LeagueStatus.COMPLETE) {
            throw new LeagueException(HttpStatus.CONFLICT, "The season is over, so team names are final.");
        }
        String before = team.getName();
        String after = league.cleanTeamName(leagueId, name, team.getId());
        // A team may keep the colour it has, whatever the palette was when it joined.
        boolean newColor = color != null && !color.isBlank() && !color.equalsIgnoreCase(team.getColor());
        if (newColor) {
            team.setColor(InviteService.teamColor(color));
        }
        team.setName(after);
        if (!before.equals(after)) {
            league.log(leagueId, "SETTINGS", before + " is now called " + after);
        }
        return team;
    }

    // Before the draft a player can leave, which frees the seat, or take back a request to join.
    @Transactional
    public void leave(int leagueId, String email) {
        League current = league.leagueForUpdate(leagueId);
        Team team = league.teamOf(leagueId, email).filter(t -> t.getStatus() != TeamStatus.REJECTED)
                .orElseThrow(() -> new LeagueException(HttpStatus.FORBIDDEN, "You don't have a team in this league."));
        LeagueService.requireStatus(current, LeagueStatus.REGISTRATION,
                "The draft has started, so teams can't leave the league any more.");
        if (current.isRunBy(email)) {
            throw new LeagueException(HttpStatus.CONFLICT,
                    "You run this league. Make someone else the commissioner before you leave.");
        }
        boolean wasPlaying = team.getStatus() == TeamStatus.ACCEPTED;
        messages.deleteByTeamId(team.getId());
        teams.delete(team);
        if (wasPlaying) {
            league.log(leagueId, "LEAVE", team.getName() + " left the league");
        }
    }

    @Transactional
    public Team remove(int leagueId, long teamId) {
        League current = league.leagueForUpdate(leagueId);
        LeagueService.requireStatus(current, LeagueStatus.REGISTRATION, "Teams can only be removed before the draft.");
        Team team = league.findTeam(leagueId, teamId);
        if (team.getStatus() != TeamStatus.ACCEPTED) {
            throw new LeagueException(HttpStatus.CONFLICT, team.getName() + " is not playing in this league.");
        }
        if (current.isRunBy(team.getOwnerEmail())) {
            throw new LeagueException(HttpStatus.CONFLICT,
                    "The commissioner's team can't be removed. Make someone else the commissioner first.");
        }
        messages.deleteByTeamId(team.getId());
        teams.delete(team);
        league.log(leagueId, "REMOVE", team.getName() + " was removed from the league");
        return team;
    }

    // Hands the league to another player in it. Works at any point in the season.
    @Transactional
    public void transferCommissioner(int leagueId, Long teamId) {
        League current = league.leagueForUpdate(leagueId);
        if (teamId == null) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Choose the team that takes over.");
        }
        Team next = league.findTeam(leagueId, teamId);
        if (next.getStatus() != TeamStatus.ACCEPTED || next.getOwnerEmail() == null) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "The commissioner must be a player in this league.");
        }
        if (current.isRunBy(next.getOwnerEmail())) {
            throw new LeagueException(HttpStatus.CONFLICT, next.getName() + " already runs this league.");
        }
        current.setCommissionerEmail(next.getOwnerEmail());
        league.log(leagueId, "SETTINGS", next.getName() + " is now the commissioner");
    }
}
