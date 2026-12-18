package com.alphadraft.skeleton.research;

import com.alphadraft.skeleton.model.DailyPrice;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

// Read-only queries over the stored closes for charts and stats. Kept apart from
// DailyPriceRepository so that interface (and its fakes in tests) stays small. They select only the
// columns they need: a year of closes is 250 rows a stock, and 125,000 for the whole pool.
public interface ResearchCloseQueries extends Repository<DailyPrice, Long> {

    // For each stock, the trading days its returns are measured from.
    interface ReferenceDays {
        Integer getStockId();

        LocalDate getWeek();

        LocalDate getMonth();

        LocalDate getThreeMonth();

        LocalDate getYear();
    }

    interface StockClose {
        Integer getStockId();

        LocalDate getTradeDate();

        BigDecimal getClosePrice();
    }

    // Each stock's newest trading date, as [stockId, tradeDate] pairs.
    @Query("select p.stockId, max(p.tradeDate) from DailyPrice p group by p.stockId")
    List<Object[]> findNewestDays();

    // For these stocks, the last trading day on or before each of the given days (null when there is
    // none after "from"). One pass over the recent closes, one row per stock.
    @Query("select p.stockId as stockId,"
            + " max(case when p.tradeDate <= :week then p.tradeDate end) as week,"
            + " max(case when p.tradeDate <= :month then p.tradeDate end) as month,"
            + " max(case when p.tradeDate <= :threeMonth then p.tradeDate end) as threeMonth,"
            + " max(case when p.tradeDate <= :year then p.tradeDate end) as year"
            + " from DailyPrice p where p.stockId in :stockIds and p.tradeDate >= :from group by p.stockId")
    List<ReferenceDays> findReferenceDays(@Param("stockIds") Collection<Integer> stockIds,
                                          @Param("week") LocalDate week, @Param("month") LocalDate month,
                                          @Param("threeMonth") LocalDate threeMonth, @Param("year") LocalDate year,
                                          @Param("from") LocalDate from);

    @Query("select p.stockId as stockId, p.tradeDate as tradeDate, p.closePrice as closePrice from DailyPrice p"
            + " where p.tradeDate in :days and p.stockId in :stockIds")
    List<StockClose> findCloses(@Param("days") Collection<LocalDate> days, @Param("stockIds") Collection<Integer> stockIds);

    // One stock's closes from a day on, oldest first.
    @Query("select new com.alphadraft.skeleton.research.ClosePoint(p.tradeDate, p.closePrice) from DailyPrice p"
            + " where p.stockId = :stockId and p.tradeDate >= :from order by p.tradeDate")
    List<ClosePoint> findSince(@Param("stockId") int stockId, @Param("from") LocalDate from);

    @Query("select max(p.tradeDate) from DailyPrice p where p.stockId = :stockId")
    LocalDate findNewestDay(@Param("stockId") int stockId);
}
