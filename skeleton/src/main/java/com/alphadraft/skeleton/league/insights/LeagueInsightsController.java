package com.alphadraft.skeleton.league.insights;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// The monthly recaps and the power rankings. Read-only, and for the league's members.
@RestController
@RequestMapping("/leagues/{leagueId}")
public class LeagueInsightsController {

    private final LeagueInsightsService insights;

    public LeagueInsightsController(LeagueInsightsService insights) {
        this.insights = insights;
    }

    @GetMapping("/recaps")
    public List<LeagueInsightsService.Issue> recaps(@PathVariable int leagueId, Authentication caller) {
        return insights.issues(leagueId, caller);
    }

    @GetMapping("/recaps/{month}")
    public LeagueInsightsService.RecapView recap(@PathVariable int leagueId, @PathVariable int month, Authentication caller) {
        return insights.recap(leagueId, month, caller);
    }

    @GetMapping("/power-rankings")
    public LeagueInsightsService.RankingsView rankings(@PathVariable int leagueId, Authentication caller,
                                                       @RequestParam(required = false) Integer month) {
        return insights.rankings(leagueId, month, caller);
    }
}
