package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.DailyPrice;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

// Stored closes for a set of stocks, for comparing the two sides of a trade.
interface RosterPriceRepository extends Repository<DailyPrice, Long> {

    // Each stock's last close on or before a day. Stocks with none that early are left out.
    @Query("select p from DailyPrice p where p.stockId in :stockIds and p.tradeDate = "
            + "(select max(q.tradeDate) from DailyPrice q where q.stockId = p.stockId and q.tradeDate <= :day)")
    List<DailyPrice> closesOn(Collection<Integer> stockIds, LocalDate day);

    // The first day each stock has a close, as [stockId, day].
    @Query("select p.stockId, min(p.tradeDate) from DailyPrice p where p.stockId in :stockIds group by p.stockId")
    List<Object[]> firstCloses(Collection<Integer> stockIds);
}
