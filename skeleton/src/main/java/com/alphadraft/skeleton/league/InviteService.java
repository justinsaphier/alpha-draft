package com.alphadraft.skeleton.league;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Starting a league as a player, and joining one through its invite link. Both seat the player
// straight away; only "ask to join" from the league list waits for the commissioner.
@Service
public class InviteService {

    private static final ZoneId MARKET_ZONE = ZoneId.of("America/New_York");

    public record PreviewTeam(String name, String color) {
    }

    // What anyone holding the link may see, signed in or not. Never an email. myStatus is the
    // signed-in caller's place in the league, or null.
    public record Preview(int leagueId, String name, LeagueStatus status, int leagueSize, int seatsLeft,
                          String firstMonth, int seasonMonths, Instant draftAt, int pickSeconds,
                          String commissionerTeamName, List<PreviewTeam> teams, String myStatus) {
    }

    private final LeagueService league;
    private final LeagueRepository leagues;
    private final TeamRepository teams;
    private final InviteCodes codes;
    private final Clock clock;

    public InviteService(LeagueService league, LeagueRepository leagues, TeamRepository teams, InviteCodes codes,
                         Clock clock) {
        this.league = league;
        this.leagues = leagues;
        this.teams = teams;
        this.codes = codes;
        this.clock = clock;
    }

    // A player starts a league: they become its commissioner and take the first seat.
    @Transactional
    public League createOwn(String email, LeagueService.Settings settings, String teamName, String teamColor) {
        YearMonth first = LeagueService.parseMonth(settings.firstMonth());
        if (first.isBefore(YearMonth.now(clock.withZone(MARKET_ZONE)))) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "The season can't start in a month that is already over.");
        }
        League created = league.create(settings);
        created.setCommissionerEmail(email);
        seat(created, email, teamName, teamColor);
        return created;
    }

    @Transactional(readOnly = true)
    public Preview preview(String code, String viewerEmail) {
        League current = byCode(code);
        List<Team> players = league.teamsWithStatus(current.getId(), TeamStatus.ACCEPTED);
        String commissioner = players.stream().filter(t -> current.isRunBy(t.getOwnerEmail()))
                .map(Team::getName).findFirst().orElse(null);
        String myStatus = viewerEmail == null ? null
                : league.teamOf(current.getId(), viewerEmail).map(t -> t.getStatus().name()).orElse(null);
        return new Preview(current.getId(), current.getName(), current.getStatus(), current.getLeagueSize(),
                Math.max(0, current.getLeagueSize() - players.size()), current.getFirstMonth(), current.getSeasonMonths(),
                current.getDraftAt(), current.getPickSeconds(), commissioner,
                players.stream().map(t -> new PreviewTeam(t.getName(), t.getColor())).toList(), myStatus);
    }

    // Joins at once, without waiting for the commissioner: having the link is the approval. A player
    // whose request is waiting or was turned down may use the link too. Returns the league's id.
    @Transactional
    public int join(String code, String email, String teamName, String teamColor) {
        League current = league.leagueForUpdate(byCode(code).getId());
        if (league.teamOf(current.getId(), email).filter(t -> t.getStatus() == TeamStatus.ACCEPTED).isPresent()) {
            throw new LeagueException(HttpStatus.CONFLICT, "You already play in this league.");
        }
        LeagueService.requireStatus(current, LeagueStatus.REGISTRATION,
                "The draft has already started, so this league can't take new teams.");
        if (league.acceptedCount(current.getId()) >= current.getLeagueSize()) {
            throw new LeagueException(HttpStatus.CONFLICT,
                    "This league is full. Ask the commissioner to make room, or start your own league.");
        }
        seat(current, email, teamName, teamColor);
        return current.getId();
    }

    // The old link stops working straight away.
    @Transactional
    public String regenerate(int leagueId) {
        League current = league.leagueForUpdate(leagueId);
        current.setInviteCode(codes.next());
        // The log is for the whole league, so it never holds the code itself.
        league.log(leagueId, "INVITE", "A new invite link was made. The old one no longer works.");
        return current.getInviteCode();
    }

    private void seat(League current, String email, String teamName, String teamColor) {
        int leagueId = current.getId();
        Team asked = league.teamOf(leagueId, email).orElse(null);
        String name = league.cleanTeamName(leagueId, teamName, asked == null ? null : asked.getId());
        String color = teamColor == null || teamColor.isBlank() ? league.nextColor(leagueId) : teamColor(teamColor);
        if (asked == null) {
            teams.save(new Team(leagueId, name, color, email.toLowerCase(), TeamStatus.ACCEPTED, false, clock.instant()));
        } else {
            asked.setName(name);
            asked.setColor(color);
            asked.setStatus(TeamStatus.ACCEPTED);
        }
        league.log(leagueId, "JOIN", name + " joined the league");
    }

    static String teamColor(String color) {
        String wanted = color == null ? "" : color.trim().toLowerCase();
        if (!BotTeams.isTeamColor(wanted)) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Choose one of the team colors.");
        }
        return wanted;
    }

    private League byCode(String code) {
        return leagues.findByInviteCode(InviteCodes.normalize(code))
                .orElseThrow(() -> new LeagueException(HttpStatus.NOT_FOUND,
                        "This invite link doesn't work. It may be mistyped, or the commissioner made a new one."));
    }
}
