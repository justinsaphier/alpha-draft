package com.alphadraft.skeleton.research;

import com.alphadraft.skeleton.model.Stock;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

// A stock's daily closes for a chart. A range ends at the stock's latest close, not at today, so the
// chart is full even when the price feed is behind.
@Service
public class StockHistoryService {

    // closes are oldest first. change is the percentage move over the closes shown.
    public record History(String ticker, String range, List<ClosePoint> closes, Double change) {
    }

    enum Range {
        ONE_MONTH("1M", Period.ofMonths(1)), THREE_MONTHS("3M", Period.ofMonths(3)), SIX_MONTHS("6M", Period.ofMonths(6)),
        ONE_YEAR("1Y", Period.ofYears(1)), ALL("ALL", null);

        private final String label;
        private final Period length;

        Range(String label, Period length) {
            this.label = label;
            this.length = length;
        }

        static Range parse(String text) {
            String wanted = text == null ? "" : text.trim().toUpperCase(Locale.ROOT);
            for (Range range : values()) {
                if (range.label.equals(wanted)) {
                    return range;
                }
            }
            throw new ResearchException(HttpStatus.BAD_REQUEST, "The range must be 1M, 3M, 6M, 1Y or ALL.");
        }
    }

    private static final LocalDate THE_BEGINNING = LocalDate.of(1970, 1, 1);

    private final StockFinder stocks;
    private final ResearchCloseQueries closes;

    public StockHistoryService(StockFinder stocks, ResearchCloseQueries closes) {
        this.stocks = stocks;
        this.closes = closes;
    }

    public History history(String ticker, String rangeText) {
        Range range = Range.parse(rangeText);
        Stock stock = stocks.byTicker(ticker);
        LocalDate newest = closes.findNewestDay(stock.getId());
        if (newest == null) {
            return new History(stock.getTicker(), range.label, List.of(), null);
        }
        List<ClosePoint> points = range.length == null ? closes.findSince(stock.getId(), THE_BEGINNING)
                : startingOnOrBefore(newest.minus(range.length), stock.getId());
        Double change = points.size() < 2 ? null
                : Returns.percent(points.get(0).close(), points.get(points.size() - 1).close());
        return new History(stock.getTicker(), range.label, points, change);
    }

    // Begins with the last close on or before the first day, the one a return over the range is measured
    // from, so a chart that starts on a weekend still moves by exactly the return shown beside it.
    private List<ClosePoint> startingOnOrBefore(LocalDate firstDay, int stockId) {
        List<ClosePoint> points = closes.findSince(stockId, firstDay.minusDays(Returns.MAX_GAP_DAYS));
        int start = 0;
        while (start + 1 < points.size() && !points.get(start + 1).date().isAfter(firstDay)) {
            start++;
        }
        return List.copyOf(points.subList(start, points.size()));
    }

    // A year of closes and a little more, which is what RecentAction needs.
    public List<ClosePoint> pastYear(Stock stock) {
        LocalDate newest = closes.findNewestDay(stock.getId());
        return newest == null ? List.of() : closes.findSince(stock.getId(), newest.minusYears(1).minusDays(Returns.MAX_GAP_DAYS + 1));
    }
}
