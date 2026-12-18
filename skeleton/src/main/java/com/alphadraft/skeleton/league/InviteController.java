package com.alphadraft.skeleton.league;

import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// Starting your own league, and joining one by its invite link.
@RestController
public class InviteController {

    // The league's settings, as in the admin form, plus the creator's own team.
    public record NewLeagueBody(String name, int leagueSize, Instant draftAt, String firstMonth, Integer pickSeconds,
                                Integer seasonMonths, String teamName, String teamColor) {

        LeagueService.Settings toSettings() {
            int seconds = pickSeconds == null ? LeagueService.DEFAULT_PICK_SECONDS : pickSeconds;
            return new LeagueService.Settings(name, leagueSize, draftAt, firstMonth, seconds, seasonMonths);
        }
    }

    // teamColor may be left out; the team then gets the next free colour.
    public record JoinBody(String teamName, String teamColor) {
    }

    private final InviteService invites;
    private final LeagueController summaries;

    public InviteController(InviteService invites, LeagueController summaries) {
        this.invites = invites;
        this.summaries = summaries;
    }

    @PostMapping("/leagues")
    public ResponseEntity<LeagueController.Summary> create(@RequestBody NewLeagueBody body, Authentication caller) {
        League created = invites.createOwn(caller.getName(), body.toSettings(), body.teamName(), body.teamColor());
        return ResponseEntity.status(HttpStatus.CREATED).body(summaries.summary(created.getId(), caller));
    }

    // Open to everyone, so a friend sees what they are joining before they make an account.
    @GetMapping("/invites/{code}")
    public InviteService.Preview preview(@PathVariable String code, Authentication caller) {
        return invites.preview(code, caller == null ? null : caller.getName());
    }

    @PostMapping("/invites/{code}/join")
    public ResponseEntity<LeagueController.Summary> join(@PathVariable String code, @RequestBody JoinBody body,
                                                         Authentication caller) {
        int leagueId = invites.join(code, caller.getName(), body.teamName(), body.teamColor());
        return ResponseEntity.status(HttpStatus.CREATED).body(summaries.summary(leagueId, caller));
    }
}
