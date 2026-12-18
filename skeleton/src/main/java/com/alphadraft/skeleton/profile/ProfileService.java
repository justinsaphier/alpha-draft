package com.alphadraft.skeleton.profile;

import com.alphadraft.skeleton.league.BotTeams;
import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueRepository;
import com.alphadraft.skeleton.league.LeagueStatus;
import com.alphadraft.skeleton.league.SeasonService;
import com.alphadraft.skeleton.league.Team;
import com.alphadraft.skeleton.league.TeamRepository;
import com.alphadraft.skeleton.league.TeamStatus;
import com.alphadraft.skeleton.league.Trophy;
import com.alphadraft.skeleton.league.TrophyRepository;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Player profiles (name, bio, credentials), the leagues each player is in, their trophies, and the
// trophy table. A player's email is only ever shown to that player.
@Service
public class ProfileService {

    static final int MAX_NAME = 40;
    static final int MAX_BIO = 1000;
    static final int MAX_CREDENTIALS = 300;

    // teamId is null once the league has been deleted: the trophy stays, but there is nothing to link to.
    public record TrophyView(int leagueId, String leagueName, Long teamId, String teamName, double points,
                             int seasonMonths, Instant awardedAt) {
    }

    // rank, teams and points are the team's place, the number of teams and the points of its finished
    // months. They are null until the season starts.
    public record Membership(int leagueId, String leagueName, String leagueStatus, long teamId, String teamName,
                             String teamStatus, Integer rank, Integer teams, Double points) {
    }

    // A player's record over every season they have played. bestFinish is the best place in a finished
    // league (bestFinishTeams is how many teams it had), null before the first one finishes.
    public record Career(int leaguesPlayed, int championships, Integer bestFinish, Integer bestFinishTeams,
                         double totalPoints) {
    }

    // email is filled in only on the player's own profile.
    public record ProfileView(long id, String email, String displayName, String publicName, String avatarColor,
                              String bio, String credentials, Role role, Career career, int trophyCount,
                              List<TrophyView> trophies, List<Membership> leagues) {
    }

    public record TrophyTableRow(int rank, long userId, String name, String avatarColor, String credentials, int wins,
                                 List<TrophyView> trophies) {
    }

    private final UserRepository users;
    private final TeamRepository teams;
    private final LeagueRepository leagues;
    private final TrophyRepository trophies;
    private final SeasonService season;

    public ProfileService(UserRepository users, TeamRepository teams, LeagueRepository leagues,
                          TrophyRepository trophies, SeasonService season) {
        this.users = users;
        this.teams = teams;
        this.leagues = leagues;
        this.trophies = trophies;
        this.season = season;
    }

    public ProfileView own(String email) {
        return view(userByEmail(email), true);
    }

    public ProfileView publicProfile(long userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ProfileException(HttpStatus.NOT_FOUND, "There is no such player."));
        return view(user, false);
    }

    @Transactional
    public ProfileView update(String email, String displayName, String bio, String credentials) {
        User user = userByEmail(email);
        String name = clean(displayName, MAX_NAME, "Display names");
        String about = clean(bio, MAX_BIO, "Bios");
        String quals = clean(credentials, MAX_CREDENTIALS, "Credentials");
        user.updateProfile(name, about, quals);
        users.save(user);
        return view(user, true);
    }

    // Players ranked by leagues won, each with the leagues they won, newest first. Players with no
    // trophy are left out.
    public List<TrophyTableRow> trophyTable() {
        Map<String, List<Trophy>> byOwner = new HashMap<>();
        for (Trophy trophy : trophies.findAll()) {
            byOwner.computeIfAbsent(trophy.getOwnerEmail().toLowerCase(), owner -> new ArrayList<>()).add(trophy);
        }
        List<TrophyTableRow> rows = new ArrayList<>();
        byOwner.forEach((owner, won) -> users.findByEmail(owner).ifPresent(user -> {
            won.sort(Comparator.comparing(Trophy::getAwardedAt).reversed());
            rows.add(new TrophyTableRow(0, user.getId(), user.publicName(), avatarColor(user), user.getCredentials(),
                    won.size(), won.stream().map(this::trophyView).toList()));
        }));
        rows.sort(Comparator.comparingInt(TrophyTableRow::wins).reversed().thenComparing(TrophyTableRow::name));
        List<TrophyTableRow> ranked = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            TrophyTableRow r = rows.get(i);
            // Players with the same number of wins share a rank.
            int rank = i > 0 && ranked.get(i - 1).wins() == r.wins() ? ranked.get(i - 1).rank() : i + 1;
            ranked.add(new TrophyTableRow(rank, r.userId(), r.name(), r.avatarColor(), r.credentials(), r.wins(), r.trophies()));
        }
        return ranked;
    }

    private ProfileView view(User user, boolean own) {
        List<TrophyView> won = trophies.findByOwnerEmailIgnoreCaseOrderByAwardedAtDesc(user.getEmail()).stream()
                .map(this::trophyView).toList();
        Map<Integer, League> byId = new HashMap<>();
        for (League league : leagues.findAll()) {
            byId.put(league.getId(), league);
        }
        List<Membership> memberships = new ArrayList<>();
        for (Team team : teams.findByOwnerEmailIgnoreCaseOrderByRequestedAtDesc(user.getEmail())) {
            League league = byId.get(team.getLeagueId());
            // Others only see the leagues a player actually plays in, not requests that are pending or turned down.
            if (league == null || (!own && team.getStatus() != TeamStatus.ACCEPTED)) {
                continue;
            }
            memberships.add(membership(team, league));
        }
        return new ProfileView(user.getId(), own ? user.getEmail() : null, user.getDisplayName(), user.publicName(),
                avatarColor(user), user.getBio(), user.getCredentials(), user.getRole(), career(memberships, won.size()),
                won.size(), won, memberships);
    }

    private Membership membership(Team team, League league) {
        boolean started = league.getStatus() == LeagueStatus.IN_SEASON || league.getStatus() == LeagueStatus.COMPLETE;
        List<SeasonService.StandingRow> table = started && team.getStatus() == TeamStatus.ACCEPTED
                ? season.standings(league.getId()) : List.of();
        SeasonService.StandingRow row = table.stream().filter(r -> r.teamId() == team.getId()).findFirst().orElse(null);
        return new Membership(league.getId(), league.getName(), league.getStatus().name(), team.getId(), team.getName(),
                team.getStatus().name(), row == null ? null : row.rank(), row == null ? null : table.size(),
                row == null ? null : row.total());
    }

    private static Career career(List<Membership> memberships, int championships) {
        List<Membership> played = memberships.stream().filter(m -> m.rank() != null).toList();
        // Among equal places, the one among more teams is the better finish.
        Membership best = played.stream().filter(m -> LeagueStatus.COMPLETE.name().equals(m.leagueStatus()))
                .min(Comparator.comparing(Membership::rank).thenComparing(Membership::teams, Comparator.reverseOrder()))
                .orElse(null);
        return new Career(played.size(), championships, best == null ? null : best.rank(),
                best == null ? null : best.teams(), played.stream().mapToDouble(Membership::points).sum());
    }

    private TrophyView trophyView(Trophy trophy) {
        Long teamId = teams.findByLeagueIdAndOwnerEmailIgnoreCase(trophy.getLeagueId(), trophy.getOwnerEmail())
                .map(Team::getId).orElse(null);
        return new TrophyView(trophy.getLeagueId(), trophy.getLeagueName(), teamId, trophy.getTeamName(), trophy.getPoints(),
                trophy.getSeasonMonths(), trophy.getAwardedAt());
    }

    // The same colour for a player everywhere, from the palette the teams use.
    static String avatarColor(User user) {
        return BotTeams.PLAYER_COLORS.get((int) (user.getId() % BotTeams.PLAYER_COLORS.size()));
    }

    private User userByEmail(String email) {
        return users.findByEmail(email)
                .orElseThrow(() -> new ProfileException(HttpStatus.NOT_FOUND, "Your account was not found."));
    }

    // Trims the text; blank becomes null. Too long is refused rather than cut off.
    private static String clean(String value, int max, String what) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw new ProfileException(HttpStatus.BAD_REQUEST, what + " are " + max + " characters or fewer.");
        }
        return trimmed;
    }
}
