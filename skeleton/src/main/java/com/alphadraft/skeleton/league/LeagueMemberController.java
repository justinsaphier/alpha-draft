package com.alphadraft.skeleton.league;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// What a player does with their own place in their leagues.
@RestController
@RequestMapping("/leagues")
public class LeagueMemberController {

    // color may be left out to keep the team's colour.
    public record TeamBody(String name, String color) {
    }

    private final LeagueMembershipService membership;
    private final LeagueOverviewService overviews;
    private final LeagueController summaries;

    public LeagueMemberController(LeagueMembershipService membership, LeagueOverviewService overviews,
                                  LeagueController summaries) {
        this.membership = membership;
        this.overviews = overviews;
        this.summaries = summaries;
    }

    // What needs doing in each league you play in, for "My leagues".
    @GetMapping("/overview")
    public List<LeagueOverviewService.Overview> overview(Authentication caller) {
        return overviews.forPlayer(caller.getName());
    }

    @PutMapping("/{leagueId}/my-team")
    public LeagueController.Summary updateTeam(@PathVariable int leagueId, @RequestBody TeamBody body,
                                               Authentication caller) {
        membership.updateOwnTeam(leagueId, caller.getName(), body.name(), body.color());
        return summaries.summary(leagueId, caller);
    }

    // Leaves the league before its draft, or takes back a request to join.
    @PostMapping("/{leagueId}/leave")
    public ResponseEntity<Void> leave(@PathVariable int leagueId, Authentication caller) {
        membership.leave(leagueId, caller.getName());
        return ResponseEntity.noContent().build();
    }
}
