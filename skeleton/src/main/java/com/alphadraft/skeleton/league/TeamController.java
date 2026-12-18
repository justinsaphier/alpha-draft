package com.alphadraft.skeleton.league;

import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Team pages, the what-if report card, and the extras of the calls page: saving as you go and copying
// last month. Reading, saving and submitting a month's calls are in LeagueController.
@RestController
@RequestMapping("/leagues/{leagueId}")
public class TeamController {

    private final TeamDetailService teams;
    private final CallService calls;

    public TeamController(TeamDetailService teams, CallService calls) {
        this.teams = teams;
        this.calls = calls;
    }

    @GetMapping("/teams/{teamId}")
    public TeamDetailService.TeamDetail team(@PathVariable int leagueId, @PathVariable long teamId, Principal principal,
                                             @RequestParam(required = false) Integer month) {
        return teams.detail(leagueId, principal.getName(), teamId, month);
    }

    @GetMapping("/teams/{teamId}/whatif/{month}")
    public TeamDetailService.WhatIfView whatIf(@PathVariable int leagueId, @PathVariable long teamId,
                                               @PathVariable int month, Principal principal) {
        return teams.whatIf(leagueId, principal.getName(), teamId, month);
    }

    @PutMapping("/calls/{month}/draft")
    public CallService.CallSheetView saveDraft(@PathVariable int leagueId, @PathVariable int month, Principal principal,
                                               @RequestBody LeagueController.CallsBody body) {
        return calls.saveDraft(leagueId, principal.getName(), month, body.directions(), body.levered());
    }

    @PostMapping("/calls/{month}/copy-previous")
    public CallService.CallSheetView copyPrevious(@PathVariable int leagueId, @PathVariable int month, Principal principal) {
        return calls.copyPrevious(leagueId, principal.getName(), month);
    }
}
