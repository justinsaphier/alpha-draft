package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Running one league, for its commissioner or the site admin: who plays, the settings, the draft and
// season, price corrections, the invite link, and deleting it. checkManager runs before every
// endpoint here, so a new one is protected without doing anything.
@RestController
@RequestMapping("/leagues/{leagueId}/manage")
public class LeagueManageController {

    // ownerId opens the player's profile. Their email is sent to the site admin only; a commissioner
    // sees the player's public name.
    public record PlayerRow(long teamId, String teamName, String color, Long ownerId, String ownerName, String email,
                            @JsonProperty("isCommissioner") boolean isCommissioner, Instant requestedAt) {
    }

    public record ManageView(int id, String name, LeagueStatus status, int leagueSize, Instant draftAt,
                             String firstMonth, int pickSeconds, int seasonMonths, int currentMonth,
                             List<String> monthLabels, String inviteCode, List<PlayerRow> pending,
                             List<PlayerRow> players, int botCount, List<String> missingPrices,
                             List<SeasonService.PriceRow> prices, List<AdminLeagueController.AuditRow> audit) {
    }

    public record TransferBody(Long teamId) {
    }

    private final LeagueAccess access;
    private final LeagueService league;
    private final LeagueMembershipService membership;
    private final InviteService invites;
    private final DraftService draft;
    private final SeasonService season;
    private final LeagueDeletionService deletion;
    private final UserRepository users;
    private final LeagueNotifications notifications;

    public LeagueManageController(LeagueAccess access, LeagueService league, LeagueMembershipService membership,
                                  InviteService invites, DraftService draft, SeasonService season,
                                  LeagueDeletionService deletion, UserRepository users,
                                  LeagueNotifications notifications) {
        this.access = access;
        this.league = league;
        this.membership = membership;
        this.invites = invites;
        this.draft = draft;
        this.season = season;
        this.deletion = deletion;
        this.users = users;
        this.notifications = notifications;
    }

    // Spring calls this before every handler in this controller.
    @ModelAttribute
    void checkManager(@PathVariable int leagueId, Authentication caller) {
        access.requireManager(leagueId, caller);
    }

    @GetMapping
    public ManageView view(@PathVariable int leagueId, Authentication caller) {
        League current = league.league(leagueId);
        List<Team> pending = league.teamsWithStatus(leagueId, TeamStatus.PENDING);
        List<Team> players = league.teamsWithStatus(leagueId, TeamStatus.ACCEPTED);
        Map<String, User> owners = new HashMap<>();
        List<String> emails = Stream.concat(pending.stream(), players.stream()).map(Team::getOwnerEmail).toList();
        if (!emails.isEmpty()) {
            users.findByEmailIn(emails).forEach(user -> owners.put(user.getEmail(), user));
        }
        boolean siteAdmin = LeagueAccess.isSiteAdmin(caller);
        int bots = (int) league.seatedTeams(leagueId).stream().filter(Team::isBot).count();
        return new ManageView(current.getId(), current.getName(), current.getStatus(), current.getLeagueSize(),
                current.getDraftAt(), current.getFirstMonth(), current.getPickSeconds(), current.getSeasonMonths(),
                current.getCurrentMonth(), CallService.labels(current), current.getInviteCode(),
                pending.stream().map(t -> row(current, t, owners, siteAdmin)).toList(),
                players.stream().map(t -> row(current, t, owners, siteAdmin)).toList(), bots,
                season.missingPrices(leagueId), season.priceTable(leagueId),
                league.recentAudit(leagueId).stream()
                        .map(a -> new AdminLeagueController.AuditRow(a.getAt(), a.getAction(), a.getDetail())).toList());
    }

    private static PlayerRow row(League current, Team team, Map<String, User> owners, boolean siteAdmin) {
        User owner = owners.get(team.getOwnerEmail());
        return new PlayerRow(team.getId(), team.getName(), team.getColor(), owner == null ? null : owner.getId(),
                owner == null ? null : owner.publicName(), siteAdmin ? team.getOwnerEmail() : null,
                current.isRunBy(team.getOwnerEmail()), team.getRequestedAt());
    }

    // Settings and schedule

    @PutMapping("/settings")
    public ResponseEntity<Void> settings(@PathVariable int leagueId,
                                         @RequestBody AdminLeagueController.SettingsBody body) {
        league.updateSettings(leagueId, body.toSettings());
        return done();
    }

    @PutMapping("/season-length")
    public ResponseEntity<Void> seasonLength(@PathVariable int leagueId,
                                             @RequestBody AdminLeagueController.LengthBody body) {
        if (body.months() == null) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Say how many months the season runs.");
        }
        league.changeSeasonLength(leagueId, body.months());
        return done();
    }

    @PutMapping("/first-month")
    public ResponseEntity<Void> firstMonth(@PathVariable int leagueId,
                                           @RequestBody AdminLeagueController.FirstMonthBody body) {
        league.changeFirstMonth(leagueId, body.firstMonth());
        return done();
    }

    // Players and invites

    @PostMapping("/teams/{teamId}/accept")
    public ResponseEntity<Void> accept(@PathVariable int leagueId, @PathVariable long teamId) {
        Team team = league.accept(leagueId, teamId);
        notifications.joinAccepted(league.league(leagueId).getName(), team);
        return done();
    }

    @PostMapping("/teams/{teamId}/reject")
    public ResponseEntity<Void> reject(@PathVariable int leagueId, @PathVariable long teamId) {
        league.reject(leagueId, teamId);
        return done();
    }

    @DeleteMapping("/teams/{teamId}")
    public ResponseEntity<Void> remove(@PathVariable int leagueId, @PathVariable long teamId) {
        membership.remove(leagueId, teamId);
        return done();
    }

    @PostMapping("/invite")
    public Map<String, String> newInvite(@PathVariable int leagueId) {
        return Map.of("inviteCode", invites.regenerate(leagueId));
    }

    @PostMapping("/commissioner")
    public ResponseEntity<Void> transfer(@PathVariable int leagueId, @RequestBody TransferBody body) {
        membership.transferCommissioner(leagueId, body.teamId());
        return done();
    }

    // Draft and season

    @PostMapping("/draft/start")
    public ResponseEntity<Void> startDraft(@PathVariable int leagueId) {
        draft.startDraft(leagueId);
        return done();
    }

    @PostMapping("/season/start")
    public ResponseEntity<Void> startSeason(@PathVariable int leagueId) {
        season.startSeason(leagueId);
        return done();
    }

    @PostMapping("/months/finalize")
    public ResponseEntity<Void> finalizeMonth(@PathVariable int leagueId) {
        season.finalizeMonth(leagueId);
        return done();
    }

    @PutMapping("/snapshots/{ticker}/{month}")
    public ResponseEntity<Void> setPrice(@PathVariable int leagueId, @PathVariable String ticker,
                                         @PathVariable int month, @RequestBody AdminLeagueController.CloseBody body) {
        season.overridePrice(leagueId, ticker, month, body.close());
        return done();
    }

    @DeleteMapping("/snapshots/{ticker}/{month}")
    public ResponseEntity<Void> clearPrice(@PathVariable int leagueId, @PathVariable String ticker,
                                           @PathVariable int month) {
        season.clearOverride(leagueId, ticker, month);
        return done();
    }

    // Deletes the league for everyone. Needs its exact name.
    @PostMapping("/delete")
    public ResponseEntity<Void> delete(@PathVariable int leagueId, @RequestBody AdminLeagueController.DeleteBody body) {
        deletion.delete(leagueId, body.confirmName());
        return done();
    }

    private static ResponseEntity<Void> done() {
        return ResponseEntity.noContent().build();
    }
}
