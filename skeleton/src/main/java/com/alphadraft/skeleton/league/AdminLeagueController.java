package com.alphadraft.skeleton.league;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// The admin console: create leagues, and in each one accept or turn down players, set the league,
// the draft day and the season length, start the draft and the season, close months, correct prices,
// read the audit log, and delete the league. ADMIN only.
@RestController
@RequestMapping("/admin/leagues")
public class AdminLeagueController {

    public record LeagueRow(int id, String name, LeagueStatus status, int seasonMonths) {
    }

    public record PlayerRow(long id, String name, String email, String status) {
    }

    public record AuditRow(Instant at, String action, String detail) {
    }

    public record AdminView(int id, String name, LeagueStatus status, int leagueSize, Instant draftAt,
                            String firstMonth, int pickSeconds, int seasonMonths, int currentMonth,
                            List<String> monthLabels, List<PlayerRow> pending, List<PlayerRow> accepted,
                            int botCount, List<String> missingPrices, List<SeasonService.PriceRow> prices,
                            List<AuditRow> audit) {
    }

    public record SettingsBody(String name, int leagueSize, Instant draftAt, String firstMonth, Integer pickSeconds,
                               Integer seasonMonths) {

        LeagueService.Settings toSettings() {
            int seconds = pickSeconds == null ? LeagueService.DEFAULT_PICK_SECONDS : pickSeconds;
            return new LeagueService.Settings(name, leagueSize, draftAt, firstMonth, seconds, seasonMonths);
        }
    }

    public record LengthBody(Integer months) {
    }

    public record FirstMonthBody(String firstMonth) {
    }

    public record CloseBody(BigDecimal close) {
    }

    public record DeleteBody(String confirmName) {
    }

    private final LeagueService league;
    private final DraftService draft;
    private final SeasonService season;
    private final LeagueDeletionService deletion;
    private final LeagueNotifications notifications;

    public AdminLeagueController(LeagueService league, DraftService draft, SeasonService season,
                                 LeagueDeletionService deletion, LeagueNotifications notifications) {
        this.league = league;
        this.draft = draft;
        this.season = season;
        this.deletion = deletion;
        this.notifications = notifications;
    }

    @GetMapping
    public List<LeagueRow> leagues() {
        return league.all().stream()
                .map(l -> new LeagueRow(l.getId(), l.getName(), l.getStatus(), l.getSeasonMonths())).toList();
    }

    @PostMapping
    public ResponseEntity<Map<String, Integer>> create(@RequestBody SettingsBody body) {
        League created = league.create(body.toSettings());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", created.getId()));
    }

    @GetMapping("/{leagueId}")
    public AdminView view(@PathVariable int leagueId) {
        League current = league.league(leagueId);
        List<PlayerRow> pending = league.teamsWithStatus(leagueId, TeamStatus.PENDING).stream()
                .map(t -> new PlayerRow(t.getId(), t.getName(), t.getOwnerEmail(), t.getStatus().name())).toList();
        List<PlayerRow> accepted = league.teamsWithStatus(leagueId, TeamStatus.ACCEPTED).stream()
                .map(t -> new PlayerRow(t.getId(), t.getName(), t.getOwnerEmail(), t.getStatus().name())).toList();
        int bots = (int) league.seatedTeams(leagueId).stream().filter(Team::isBot).count();
        List<AuditRow> audit = league.recentAudit(leagueId).stream()
                .map(a -> new AuditRow(a.getAt(), a.getAction(), a.getDetail())).toList();
        return new AdminView(current.getId(), current.getName(), current.getStatus(), current.getLeagueSize(),
                current.getDraftAt(), current.getFirstMonth(), current.getPickSeconds(), current.getSeasonMonths(),
                current.getCurrentMonth(), CallService.labels(current), pending, accepted, bots,
                season.missingPrices(leagueId), season.priceTable(leagueId), audit);
    }

    @PutMapping("/{leagueId}/settings")
    public ResponseEntity<Void> settings(@PathVariable int leagueId, @RequestBody SettingsBody body) {
        league.updateSettings(leagueId, body.toSettings());
        return ResponseEntity.noContent().build();
    }

    // How many months the season runs. Can change until the season is complete.
    @PutMapping("/{leagueId}/season-length")
    public ResponseEntity<Void> seasonLength(@PathVariable int leagueId, @RequestBody LengthBody body) {
        if (body == null || body.months() == null) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Say how many months the season runs.");
        }
        league.changeSeasonLength(leagueId, body.months());
        return ResponseEntity.noContent().build();
    }

    // The first month of the season. Can change until the season starts.
    @PutMapping("/{leagueId}/first-month")
    public ResponseEntity<Void> firstMonth(@PathVariable int leagueId, @RequestBody FirstMonthBody body) {
        league.changeFirstMonth(leagueId, body == null ? null : body.firstMonth());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{leagueId}/teams/{id}/accept")
    public ResponseEntity<Void> accept(@PathVariable int leagueId, @PathVariable long id) {
        Team team = league.accept(leagueId, id);
        notifications.joinAccepted(league.league(leagueId).getName(), team);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{leagueId}/teams/{id}/reject")
    public ResponseEntity<Void> reject(@PathVariable int leagueId, @PathVariable long id) {
        league.reject(leagueId, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{leagueId}/draft/start")
    public ResponseEntity<Void> startDraft(@PathVariable int leagueId) {
        draft.startDraft(leagueId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{leagueId}/season/start")
    public ResponseEntity<Void> startSeason(@PathVariable int leagueId) {
        season.startSeason(leagueId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{leagueId}/months/finalize")
    public ResponseEntity<Void> finalizeMonth(@PathVariable int leagueId) {
        season.finalizeMonth(leagueId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{leagueId}/snapshots/{ticker}/{month}")
    public ResponseEntity<Void> setPrice(@PathVariable int leagueId, @PathVariable String ticker,
                                         @PathVariable int month, @RequestBody CloseBody body) {
        season.overridePrice(leagueId, ticker, month, body == null ? null : body.close());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{leagueId}/snapshots/{ticker}/{month}")
    public ResponseEntity<Void> clearPrice(@PathVariable int leagueId, @PathVariable String ticker,
                                           @PathVariable int month) {
        season.clearOverride(leagueId, ticker, month);
        return ResponseEntity.noContent().build();
    }

    // Deletes the league: teams, draft, calls, prices and history. Needs the league's exact name.
    @PostMapping("/{leagueId}/delete")
    public ResponseEntity<Void> deleteLeague(@PathVariable int leagueId, @RequestBody DeleteBody body) {
        deletion.delete(leagueId, body == null ? null : body.confirmName());
        return ResponseEntity.noContent().build();
    }
}
