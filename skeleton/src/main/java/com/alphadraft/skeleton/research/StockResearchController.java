package com.alphadraft.skeleton.research;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Research on the stock pool, for any signed-in user. Editing the pool is StockController's job.
@RestController
@RequestMapping("/stocks")
public class StockResearchController {

    private final StockStatsService stats;
    private final StockHistoryService history;
    private final StockCardService cards;

    public StockResearchController(StockStatsService stats, StockHistoryService history, StockCardService cards) {
        this.stats = stats;
        this.history = history;
        this.cards = cards;
    }

    @GetMapping("/stats")
    public List<StockStatsService.StatsRow> stats() {
        return stats.all();
    }

    @GetMapping("/{ticker}/history")
    public StockHistoryService.History history(@PathVariable String ticker,
                                               @RequestParam(defaultValue = "3M") String range) {
        return history.history(ticker, range);
    }

    @GetMapping("/{ticker}/card")
    public StockCardService.Card card(@PathVariable String ticker, @RequestParam(required = false) Integer leagueId,
                                      Authentication viewer) {
        return cards.card(ticker, leagueId, viewer.getName(), LeagueStockController.isSiteAdmin(viewer));
    }

    @GetMapping("/{ticker}/news")
    public StockCardService.NewsView news(@PathVariable String ticker) {
        return cards.news(ticker);
    }
}
