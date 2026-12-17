package com.alphadraft.skeleton.price.live;

import com.alphadraft.skeleton.model.DailyPrice;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

// Read-only query for live prices, kept apart from DailyPriceRepository so that interface (and
// its fakes in other tests) stay as they are.
public interface LiveCloseQueries extends Repository<DailyPrice, Long> {

    // For each stock, the close stored just before its latest one: what the latest close's daily
    // change is measured against.
    @Query("select p from DailyPrice p where p.tradeDate = ("
            + "select max(q.tradeDate) from DailyPrice q where q.stockId = p.stockId and q.tradeDate < ("
            + "select max(r.tradeDate) from DailyPrice r where r.stockId = p.stockId))")
    List<DailyPrice> findCloseBeforeLatestForEachStock();
}
