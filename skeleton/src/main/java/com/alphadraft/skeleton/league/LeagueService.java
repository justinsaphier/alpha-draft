package com.alphadraft.skeleton.league;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The leagues: creating them, their settings and season length, player requests, and the
// commissioner's accept/reject decisions. Invites are in InviteService, and what members and
// commissioners do to teams in LeagueMembershipService. Every call names the league it is about.
@Service
public class LeagueService {

    public static final int MIN_SIZE = 6;
    public static final int MAX_SIZE = 10;
    public static final int MIN_SEASON_MONTHS = 1;
    public static final int MAX_SEASON_MONTHS = 12;
    public static final int DEFAULT_PICK_SECONDS = 90;

    // What the commissioner chooses for a league. seasonMonths may be null to keep the current length.
    public record Settings(String name, int leagueSize, Instant draftAt, String firstMonth, int pickSeconds,
                           Integer seasonMonths) {
    }

    private final LeagueRepository leagues;
    private final TeamRepository teams;
    private final LeagueAuditRepository audit;
    private final Clock clock;
    private final InviteCodes inviteCodes;
    private final EntityManager entities;

    public LeagueService(LeagueRepository leagues, TeamRepository teams, LeagueAuditRepository audit, Clock clock,
                         InviteCodes inviteCodes, EntityManager entities) {
        this.leagues = leagues;
        this.teams = teams;
        this.audit = audit;
        this.clock = clock;
        this.inviteCodes = inviteCodes;
        this.entities = entities;
    }

    public League league(int leagueId) {
        return leagues.findById(leagueId)
                .orElseThrow(() -> new LeagueException(HttpStatus.NOT_FOUND, "There is no such league."));
    }

    // The league as it is in the database now, held until the caller's transaction ends, so two players
    // cannot take the last seat at the same moment. The refresh matters: earlier in the request the
    // league may have been read without the lock. The flush keeps this transaction's own changes.
    @Transactional
    public League leagueForUpdate(int leagueId) {
        League league = league(leagueId);
        entities.flush();
        entities.refresh(league, LockModeType.PESSIMISTIC_WRITE);
        return league;
    }

    public List<League> all() {
        return leagues.findAllByOrderByIdAsc();
    }

    public Optional<Team> teamOf(int leagueId, String email) {
        return teams.findByLeagueIdAndOwnerEmailIgnoreCase(leagueId, email);
    }

    // Every team the player has, in any league.
    public List<Team> teamsOwnedBy(String email) {
        return teams.findByOwnerEmailIgnoreCaseOrderByRequestedAtDesc(email);
    }

    public List<Team> teamsWithStatus(int leagueId, TeamStatus status) {
        return teams.findByLeagueIdAndStatusOrderByRequestedAtAsc(leagueId, status);
    }

    // Accepted players and bots: the teams that play the season.
    public List<Team> seatedTeams(int leagueId) {
        return teams.findByLeagueIdAndStatusIn(leagueId, List.of(TeamStatus.ACCEPTED, TeamStatus.BOT));
    }

    // The seated teams of every league, in one query.
    public List<Team> seatedTeamsInEveryLeague() {
        return teams.findByStatusIn(List.of(TeamStatus.ACCEPTED, TeamStatus.BOT));
    }

    public List<LeagueAudit> recentAudit(int leagueId) {
        return audit.findTop50ByLeagueIdOrderByAtDesc(leagueId);
    }

    @Transactional
    public League create(Settings settings) {
        League league = new League(League.DEFAULT_NAME, League.DEFAULT_SIZE, LeagueStatus.REGISTRATION);
        int months = settings.seasonMonths() == null ? League.DEFAULT_SEASON_MONTHS : settings.seasonMonths();
        requireSeasonMonths(months);
        apply(league, settings, 0);
        league.setSeasonMonths(months);
        league.setInviteCode(inviteCodes.next());
        league = leagues.save(league);
        log(league.getId(), "CREATE", "League \"" + league.getName() + "\" created: " + league.getLeagueSize()
                + " teams, a " + months + "-month season from " + league.getFirstMonth());
        return league;
    }

    @Transactional
    public Team join(int leagueId, String email, String teamName) {
        League league = leagueForUpdate(leagueId);
        requireStatus(league, LeagueStatus.REGISTRATION, "This league is not taking sign-ups right now.");
        teamOf(leagueId, email).ifPresent(LeagueService::refuseSecondTeam);
        String name = cleanTeamName(leagueId, teamName, null);
        Instant now = clock.instant();
        Team team = teams.save(new Team(leagueId, name, nextColor(leagueId), email.toLowerCase(),
                TeamStatus.PENDING, false, now));
        log(leagueId, "REQUEST", name + " asked to join the league");
        return team;
    }

    @Transactional
    public Team accept(int leagueId, long teamId) {
        League league = leagueForUpdate(leagueId);
        requireStatus(league, LeagueStatus.REGISTRATION, "Players can only be accepted before the draft.");
        Team team = findTeam(leagueId, teamId);
        if (team.getStatus() != TeamStatus.PENDING) {
            throw new LeagueException(HttpStatus.CONFLICT, team.getName() + " is not waiting for a decision.");
        }
        if (acceptedCount(leagueId) >= league.getLeagueSize()) {
            throw new LeagueException(HttpStatus.CONFLICT,
                    "The league is full at " + league.getLeagueSize() + " teams. Raise the league size first.");
        }
        team.setStatus(TeamStatus.ACCEPTED);
        log(leagueId, "JOIN", team.getName() + " joined the league");
        return team;
    }

    @Transactional
    public Team reject(int leagueId, long teamId) {
        requireStatus(leagueForUpdate(leagueId), LeagueStatus.REGISTRATION, "Players can only be turned down before the draft.");
        Team team = findTeam(leagueId, teamId);
        if (team.getStatus() != TeamStatus.PENDING) {
            throw new LeagueException(HttpStatus.CONFLICT, team.getName() + " is not waiting for a decision.");
        }
        team.setStatus(TeamStatus.REJECTED);
        log(leagueId, "REJECT", team.getName() + " was turned down");
        return team;
    }

    // Name, size, draft time, first month and pick timer can change until the draft starts.
    @Transactional
    public League updateSettings(int leagueId, Settings settings) {
        League league = leagueForUpdate(leagueId);
        requireStatus(league, LeagueStatus.REGISTRATION, "Settings can only change before the draft.");
        if (settings.seasonMonths() != null) {
            requireSeasonMonths(settings.seasonMonths());
        }
        apply(league, settings, acceptedCount(leagueId));
        if (settings.seasonMonths() != null) {
            league.setSeasonMonths(settings.seasonMonths());
        }
        log(leagueId, "SETTINGS", "League \"" + league.getName() + "\": " + league.getLeagueSize() + " teams, "
                + league.getPickSeconds() + " seconds a pick, draft "
                + (league.getDraftAt() == null ? "started by hand" : "at " + league.getDraftAt())
                + ", a " + league.getSeasonMonths() + "-month season from " + league.getFirstMonth());
        return league;
    }

    // How long the season runs. It can change at any time before the season is over, but never so
    // that a month which has already started (or finished) falls outside the season.
    @Transactional
    public League changeSeasonLength(int leagueId, int months) {
        League league = league(leagueId);
        requireSeasonMonths(months);
        if (league.getStatus() == LeagueStatus.COMPLETE) {
            throw new LeagueException(HttpStatus.CONFLICT, "The season is over, so its length is final.");
        }
        if (league.getStatus() == LeagueStatus.IN_SEASON && months <= league.getCurrentMonth()) {
            throw new LeagueException(HttpStatus.CONFLICT, "Month " + (league.getCurrentMonth() + 1)
                    + " is already live. The season needs at least " + (league.getCurrentMonth() + 1) + " months.");
        }
        int before = league.getSeasonMonths();
        league.setSeasonMonths(months);
        log(leagueId, "SETTINGS", "Season length changed from " + before + " to " + months + " months");
        return league;
    }

    // The first month of the season. It can change until the season starts, so a league drafted
    // without one (or with the wrong one) can still be set up.
    @Transactional
    public League changeFirstMonth(int leagueId, String firstMonth) {
        League league = league(leagueId);
        if (league.getStatus() == LeagueStatus.IN_SEASON || league.getStatus() == LeagueStatus.COMPLETE) {
            throw new LeagueException(HttpStatus.CONFLICT, "The season has started, so its first month is fixed.");
        }
        YearMonth first = parseMonth(firstMonth);
        String before = league.getFirstMonth();
        league.setFirstMonth(first.toString());
        log(leagueId, "SETTINGS", "First month of the season changed from " + (before == null ? "unset" : before)
                + " to " + first);
        return league;
    }

    @Transactional
    public void log(int leagueId, String action, String detail) {
        audit.save(new LeagueAudit(leagueId, clock.instant(), action, detail));
    }

    public static YearMonth parseMonth(String value) {
        try {
            return YearMonth.parse(value == null ? "" : value.trim());
        } catch (RuntimeException e) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "The first month of the season must look like 2026-12.");
        }
    }

    public static void requireStatus(League league, LeagueStatus expected, String message) {
        if (league.getStatus() != expected) {
            throw new LeagueException(HttpStatus.CONFLICT, message);
        }
    }

    // Checks and copies the settings every league shares onto the league.
    private void apply(League league, Settings settings, long accepted) {
        if (settings.pickSeconds() < 30 || settings.pickSeconds() > 600) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "A pick has between 30 seconds and 10 minutes.");
        }
        if (settings.name() == null || settings.name().isBlank()) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "The league needs a name.");
        }
        if (settings.name().trim().length() > 60) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "League names are 60 characters or fewer.");
        }
        if (settings.leagueSize() < MIN_SIZE || settings.leagueSize() > MAX_SIZE) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "A league has " + MIN_SIZE + " to " + MAX_SIZE + " teams.");
        }
        if (accepted > settings.leagueSize()) {
            throw new LeagueException(HttpStatus.CONFLICT,
                    accepted + " players are already accepted. Choose a size of at least " + accepted + ".");
        }
        if (settings.draftAt() != null && !settings.draftAt().isAfter(clock.instant())) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Pick a draft time in the future.");
        }
        YearMonth first = parseMonth(settings.firstMonth());
        league.setName(settings.name().trim());
        league.setLeagueSize(settings.leagueSize());
        league.setDraftAt(settings.draftAt());
        league.setFirstMonth(first.toString());
        league.setPickSeconds(settings.pickSeconds());
    }

    private static void requireSeasonMonths(int months) {
        if (months < MIN_SEASON_MONTHS || months > MAX_SEASON_MONTHS) {
            throw new LeagueException(HttpStatus.BAD_REQUEST,
                    "A season runs " + MIN_SEASON_MONTHS + " to " + MAX_SEASON_MONTHS + " months.");
        }
    }

    // The team name trimmed, or an error the player can act on. Names are unique among the league's
    // teams, requests included; ownTeamId is the team being renamed, which may keep its name.
    public String cleanTeamName(int leagueId, String teamName, Long ownTeamId) {
        String name = teamName == null ? "" : teamName.trim().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Give your team a name.");
        }
        if (name.length() > 40) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Team names are 40 characters or fewer.");
        }
        boolean taken = teams.findByLeagueId(leagueId).stream()
                .filter(team -> team.getStatus() != TeamStatus.REJECTED)
                .filter(team -> ownTeamId == null || team.getId() != ownTeamId)
                .anyMatch(team -> team.getName().equalsIgnoreCase(name));
        if (taken || BotTeams.isBotName(name)) {
            throw new LeagueException(HttpStatus.CONFLICT, "Another team is called " + name + ". Choose a different name.");
        }
        return name;
    }

    // The first player colour no team in the league has, or the next in turn when all are used.
    public String nextColor(int leagueId) {
        List<Team> existing = teams.findByLeagueId(leagueId);
        return BotTeams.PLAYER_COLORS.stream()
                .filter(color -> existing.stream().noneMatch(team -> color.equals(team.getColor())))
                .findFirst()
                .orElse(BotTeams.PLAYER_COLORS.get(existing.size() % BotTeams.PLAYER_COLORS.size()));
    }

    private static void refuseSecondTeam(Team team) {
        throw new LeagueException(HttpStatus.CONFLICT, switch (team.getStatus()) {
            case PENDING -> "You have already asked to join. The commissioner has not answered yet.";
            case REJECTED -> "Your request was turned down. Ask the commissioner for an invite link to join.";
            default -> "You already have a team in this league.";
        });
    }

    public long acceptedCount(int leagueId) {
        return teams.findByLeagueIdAndStatusIn(leagueId, List.of(TeamStatus.ACCEPTED)).size();
    }

    public Team findTeam(int leagueId, long teamId) {
        return teams.findById(teamId)
                .filter(t -> t.getLeagueId() == leagueId)
                .orElseThrow(() -> new LeagueException(HttpStatus.NOT_FOUND, "No such team in this league."));
    }
}
