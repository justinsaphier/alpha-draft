package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.model.DailyPrice;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

// Stored closes for a set of stocks, for comparing the two sides of a trade.
interface RosterPriceRepository extends Repository<DailyPrice, Long> {

    // The last day in a period that each stock has a close for, as [stockId, day]. Read before the
    // closes themselves: one query with this nested inside took minutes on a year of prices.
    @Query("select p.stockId, max(p.tradeDate) from DailyPrice p"
            + " where p.stockId in :stockIds and p.tradeDate between :from and :day group by p.stockId")
    List<Object[]> lastDays(Collection<Integer> stockIds, LocalDate from, LocalDate day);

    @Query("select p from DailyPrice p where p.stockId in :stockIds and p.tradeDate in :days")
    List<DailyPrice> closesOn(Collection<Integer> stockIds, Collection<LocalDate> days);

    // The same two for every stock. A whole pool is read this way and narrowed down afterwards, because
    // the dev database checks each row against a list of ids one by one.
    @Query("select p.stockId, max(p.tradeDate) from DailyPrice p where p.tradeDate between :from and :day group by p.stockId")
    List<Object[]> lastDaysOfAll(LocalDate from, LocalDate day);

    @Query("select p from DailyPrice p where p.tradeDate in :days")
    List<DailyPrice> allClosesOn(Collection<LocalDate> days);

    // The first day each stock has a close, as [stockId, day].
    @Query("select p.stockId, min(p.tradeDate) from DailyPrice p where p.stockId in :stockIds group by p.stockId")
    List<Object[]> firstCloses(Collection<Integer> stockIds);
}
