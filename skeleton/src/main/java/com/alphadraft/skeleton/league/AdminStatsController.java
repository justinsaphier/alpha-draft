package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.repository.StockRepository;
import com.alphadraft.skeleton.repository.UserRepository;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// The site at a glance, for the admin page. ADMIN only, like everything under /admin.
@RestController
public class AdminStatsController {

    // lastPriceDate is the newest stored close, or null before the first price refresh.
    public record SiteStats(long users, int leagues, Map<LeagueStatus, Integer> leaguesByStatus, int playerTeams,
                            int stocks, LocalDate lastPriceDate) {
    }

    private final UserRepository users;
    private final LeagueService league;
    private final StockRepository stocks;
    private final DailyPriceRepository prices;

    public AdminStatsController(UserRepository users, LeagueService league, StockRepository stocks,
                                DailyPriceRepository prices) {
        this.users = users;
        this.league = league;
        this.stocks = stocks;
        this.prices = prices;
    }

    @GetMapping("/admin/stats")
    public SiteStats stats() {
        List<League> all = league.all();
        Map<LeagueStatus, Integer> byStatus = new EnumMap<>(LeagueStatus.class);
        for (LeagueStatus status : LeagueStatus.values()) {
            byStatus.put(status, 0);
        }
        all.forEach(l -> byStatus.merge(l.getStatus(), 1, Integer::sum));
        int playerTeams = (int) league.seatedTeamsInEveryLeague().stream().filter(team -> !team.isBot()).count();
        LocalDate lastPrice = prices.findLatestForEachStock().stream().map(DailyPrice::getTradeDate)
                .max(Comparator.naturalOrder()).orElse(null);
        return new SiteStats(users.count(), all.size(), byStatus, playerTeams, stocks.findAll().size(), lastPrice);
    }
}
