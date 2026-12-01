package com.alphadraft.skeleton.profile;

import com.alphadraft.skeleton.league.League;
import com.alphadraft.skeleton.league.LeagueRepository;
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
import java.util.Optional;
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

    public record TrophyView(int leagueId, String leagueName, String teamName, double points, int seasonMonths,
                             Instant awardedAt) {
    }

    public record Membership(int leagueId, String leagueName, String leagueStatus, String teamName, String teamStatus) {
    }

    // email is filled in only on the player's own profile.
    public record ProfileView(long id, String email, String displayName, String publicName, String bio,
                              String credentials, Role role, int trophyCount, List<TrophyView> trophies,
                              List<Membership> leagues) {
    }

    public record TrophyTableRow(int rank, long userId, String name, String credentials, int wins) {
    }

    private final UserRepository users;
    private final TeamRepository teams;
    private final LeagueRepository leagues;
    private final TrophyRepository trophies;

    public ProfileService(UserRepository users, TeamRepository teams, LeagueRepository leagues,
                          TrophyRepository trophies) {
        this.users = users;
        this.teams = teams;
        this.leagues = leagues;
        this.trophies = trophies;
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

    // Players ranked by leagues won. Players with no trophy are left out.
    public List<TrophyTableRow> trophyTable() {
        Map<String, Integer> wins = new HashMap<>();
        for (Trophy trophy : trophies.findAll()) {
            wins.merge(trophy.getOwnerEmail().toLowerCase(), 1, Integer::sum);
        }
        List<TrophyTableRow> rows = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : wins.entrySet()) {
            Optional<User> user = users.findByEmail(entry.getKey());
            user.ifPresent(u -> rows.add(new TrophyTableRow(0, u.getId(), u.publicName(), u.getCredentials(), entry.getValue())));
        }
        rows.sort(Comparator.comparingInt(TrophyTableRow::wins).reversed().thenComparing(TrophyTableRow::name));
        List<TrophyTableRow> ranked = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            TrophyTableRow r = rows.get(i);
            // Players with the same number of wins share a rank.
            int rank = i > 0 && ranked.get(i - 1).wins() == r.wins() ? ranked.get(i - 1).rank() : i + 1;
            ranked.add(new TrophyTableRow(rank, r.userId(), r.name(), r.credentials(), r.wins()));
        }
        return ranked;
    }

    private ProfileView view(User user, boolean own) {
        List<TrophyView> won = trophies.findByOwnerEmailIgnoreCaseOrderByAwardedAtDesc(user.getEmail()).stream()
                .map(t -> new TrophyView(t.getLeagueId(), t.getLeagueName(), t.getTeamName(), t.getPoints(),
                        t.getSeasonMonths(), t.getAwardedAt()))
                .toList();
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
            memberships.add(new Membership(league.getId(), league.getName(), league.getStatus().name(),
                    team.getName(), team.getStatus().name()));
        }
        return new ProfileView(user.getId(), own ? user.getEmail() : null, user.getDisplayName(), user.publicName(),
                user.getBio(), user.getCredentials(), user.getRole(), won.size(), won, memberships);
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
