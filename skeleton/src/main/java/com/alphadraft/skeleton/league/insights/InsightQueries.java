package com.alphadraft.skeleton.league.insights;

import com.alphadraft.skeleton.model.DailyPrice;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

// Read-only lookups for the recap: the pool's closes around a month's end, and when months were scored.
interface InsightQueries extends Repository<DailyPrice, Long> {

    // Every stock's closes in the last days of each month of a period, as [stockId, day, close]: one pass
    // over the prices however many months it spans. The last one per stock is picked in memory, because
    // asking the database for it (a nested max) is far slower on a year of prices.
    @Query("select p.stockId, p.tradeDate, p.closePrice from DailyPrice p"
            + " where p.tradeDate between :from and :to and day(p.tradeDate) >= :firstDay")
    List<Object[]> closesLateInMonth(LocalDate from, LocalDate to, int firstDay);

    @Query("select a.at from LeagueAudit a where a.leagueId = :leagueId and a.action = 'SCORE' order by a.at, a.id")
    List<Instant> scoredAt(int leagueId);
}
