package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.repository.DailyPriceJpaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

// The previous-close query on a real (H2) database.
@DataJpaTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:live-close-queries-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password="
})
class LiveCloseQueriesTest {

    @Autowired
    private DailyPriceJpaRepository prices;

    @Autowired
    private LiveCloseQueries queries;

    private void close(int stockId, String day, String price) {
        prices.save(new DailyPrice(stockId, LocalDate.parse(day), new BigDecimal(price), "twelvedata"));
    }

    @Test
    void findsTheCloseJustBeforeEachStocksLatestOne() {
        close(1, "2026-12-11", "220.0000");
        close(1, "2026-12-15", "228.0000");
        close(1, "2026-12-16", "230.5000");
        close(2, "2026-12-16", "310.2500"); // only one close: nothing before it
        close(3, "2026-12-10", "99.0000");  // stopped trading a week ago
        close(3, "2026-12-11", "101.0000");

        Map<Integer, DailyPrice> before = queries.findCloseBeforeLatestForEachStock().stream()
                .collect(Collectors.toMap(DailyPrice::getStockId, p -> p));

        assertEquals(2, before.size());
        assertEquals(LocalDate.parse("2026-12-15"), before.get(1).getTradeDate());
        assertEquals(0, new BigDecimal("228").compareTo(before.get(1).getClosePrice()));
        assertEquals(LocalDate.parse("2026-12-10"), before.get(3).getTradeDate());
    }
}
