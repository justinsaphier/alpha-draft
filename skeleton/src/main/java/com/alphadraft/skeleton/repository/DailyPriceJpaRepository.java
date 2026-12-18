package com.alphadraft.skeleton.repository;

import com.alphadraft.skeleton.model.DailyPrice;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

// Spring Data generates the implementation at startup. JpaDailyPriceRepository adapts it to the
// DailyPriceRepository interface the rest of the app uses.
public interface DailyPriceJpaRepository extends JpaRepository<DailyPrice, Long> {

    boolean existsByStockIdAndTradeDate(int stockId, LocalDate tradeDate);

    // Each stock's newest trading date, as [stockId, tradeDate] pairs.
    @Query("select p.stockId, max(p.tradeDate) from DailyPrice p group by p.stockId")
    List<Object[]> findNewestTradeDates();

    List<DailyPrice> findByTradeDateInAndStockIdIn(Collection<LocalDate> tradeDates, Collection<Integer> stockIds);
}
