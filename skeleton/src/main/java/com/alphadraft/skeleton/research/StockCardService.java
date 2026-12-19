package com.alphadraft.skeleton.research;

import com.alphadraft.skeleton.model.Stock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

// Everything a stock's "player card" shows, in one answer: who the company is, how the stock has moved,
// a small chart, headlines, and who has it in the viewer's league.
@Service
public class StockCardService {

    // league is null outside a league, or when the viewer is not in it. newsPending means headlines were
    // just asked for: GET /stocks/{ticker}/news has them in a moment. moreNewsUrl always works.
    public record Card(int stockId, String ticker, String name, String sector, StockProfileService.Profile profile,
                       RecentAction recentAction, List<ClosePoint> sparkline, List<Headline> headlines,
                       boolean newsAvailable, boolean newsPending, boolean newsStale, String moreNewsUrl,
                       LeagueStockService.Ownership league) {
    }

    public record NewsView(String ticker, List<Headline> headlines, boolean newsAvailable, boolean newsPending,
                           boolean newsStale, String moreNewsUrl) {
    }

    // The card is opened while a draft clock runs, so it waits for headlines only for a moment.
    private static final Duration CARD_PATIENCE = Duration.ofMillis(600);
    private static final Duration NEWS_PATIENCE = Duration.ofSeconds(6);

    private final StockFinder stocks;
    private final StockProfileService profiles;
    private final StockHistoryService history;
    private final StockNewsService news;
    private final LeagueStockService leagueStocks;

    public StockCardService(StockFinder stocks, StockProfileService profiles, StockHistoryService history,
                            StockNewsService news, LeagueStockService leagueStocks) {
        this.stocks = stocks;
        this.profiles = profiles;
        this.history = history;
        this.news = news;
        this.leagueStocks = leagueStocks;
    }

    public Card card(String ticker, Integer leagueId, String viewerEmail, boolean siteAdmin) {
        Stock stock = stocks.byTicker(ticker);
        List<ClosePoint> year = history.pastYear(stock);
        StockNewsService.News latest = news.news(stock.getTicker(), CARD_PATIENCE);
        LeagueStockService.Ownership league = leagueId == null ? null
                : leagueStocks.ownershipFor(leagueId, stock, viewerEmail, siteAdmin).orElse(null);
        return new Card(stock.getId(), stock.getTicker(), stock.getName(), stock.getSector(), profiles.profile(stock),
                RecentAction.from(year), lastThreeMonths(year), latest.headlines(), latest.newsAvailable(),
                latest.pending(), latest.stale(), moreNewsUrl(stock.getTicker()), league);
    }

    public NewsView news(String ticker) {
        Stock stock = stocks.byTicker(ticker);
        StockNewsService.News latest = news.news(stock.getTicker(), NEWS_PATIENCE);
        return new NewsView(stock.getTicker(), latest.headlines(), latest.newsAvailable(), latest.pending(),
                latest.stale(), moreNewsUrl(stock.getTicker()));
    }

    private static List<ClosePoint> lastThreeMonths(List<ClosePoint> year) {
        if (year.isEmpty()) {
            return List.of();
        }
        LocalDate from = Returns.threeMonthStart(year.get(year.size() - 1).date());
        return year.stream().filter(point -> !point.date().isBefore(from)).toList();
    }

    // Yahoo writes share classes with a dash: BRK.B is BRK-B there.
    static String moreNewsUrl(String ticker) {
        return "https://finance.yahoo.com/quote/" + ticker.replace('.', '-') + "/news";
    }
}
