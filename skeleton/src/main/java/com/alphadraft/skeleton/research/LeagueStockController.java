package com.alphadraft.skeleton.research;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// One stock inside one league. Members (and site admins) only.
@RestController
@RequestMapping("/leagues/{leagueId}/stocks")
public class LeagueStockController {

    private final LeagueStockService stocks;

    public LeagueStockController(LeagueStockService stocks) {
        this.stocks = stocks;
    }

    @GetMapping("/{ticker}")
    public LeagueStockService.LeagueStock stock(@PathVariable int leagueId, @PathVariable String ticker,
                                                Authentication viewer) {
        return stocks.stockInLeague(leagueId, ticker, viewer.getName(), isSiteAdmin(viewer));
    }

    static boolean isSiteAdmin(Authentication viewer) {
        return viewer.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
