package com.alphadraft.skeleton.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.model.DailyPrice;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

// In-memory H2, rolled back after each test; no Supabase credentials needed.
@DataJpaTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:daily-price-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password="
})
class JpaDailyPriceRepositoryTest {

    private static final LocalDate FRIDAY = LocalDate.of(2026, 11, 13);

    @Autowired
    private DailyPriceJpaRepository dailyPriceJpaRepository;

    @Autowired
    private EntityManager entityManager;

    private DailyPriceRepository repository;

    @BeforeEach
    void setUp() {
        repository = new JpaDailyPriceRepository(dailyPriceJpaRepository);
    }

    @Test
    void existsIsTrueOnlyForTheSavedStockAndDay() {
        repository.save(new DailyPrice(1, FRIDAY, new BigDecimal("230.5000"), "twelvedata"));

        assertTrue(repository.exists(1, FRIDAY));
        assertFalse(repository.exists(1, FRIDAY.minusDays(1)));
        assertFalse(repository.exists(2, FRIDAY));
    }

    @Test
    void latestForEachStockIsTheNewestCloseOfEachStock() {
        repository.save(new DailyPrice(1, FRIDAY.minusDays(1), new BigDecimal("225.0000"), "twelvedata"));
        repository.save(new DailyPrice(1, FRIDAY, new BigDecimal("230.5000"), "twelvedata"));
        repository.save(new DailyPrice(2, FRIDAY, new BigDecimal("310.2500"), "twelvedata"));

        List<DailyPrice> latest = repository.findLatestForEachStock();

        assertEquals(2, latest.size());
        assertEquals(new BigDecimal("230.5000"),
                latest.stream().filter(p -> p.getStockId() == 1).findFirst().orElseThrow().getClosePrice().setScale(4));
        assertEquals(new BigDecimal("310.2500"),
                latest.stream().filter(p -> p.getStockId() == 2).findFirst().orElseThrow().getClosePrice().setScale(4));
    }

    // The query this method used before, which ran a subquery per stored price. The new one must find
    // exactly the same rows: stocks whose newest close is on different days, a stock with a single old
    // close (as left behind by a stock removed from the pool) and stocks sharing their newest day.
    @Test
    void latestForEachStockFindsWhatTheOldSubqueryFound() {
        LocalDate[] days = {FRIDAY.minusDays(4), FRIDAY.minusDays(3), FRIDAY.minusDays(2), FRIDAY.minusDays(1), FRIDAY};
        for (int stock = 1; stock <= 6; stock++) {
            int lastDay = stock == 3 ? 0 : stock == 2 ? 3 : 4;
            for (int day = 0; day <= lastDay; day++) {
                repository.save(new DailyPrice(stock, days[day], new BigDecimal(100 + stock * 10 + day), "twelvedata"));
            }
        }
        repository.save(new DailyPrice(99, FRIDAY.minusDays(30), new BigDecimal("12.0000"), "twelvedata"));
        dailyPriceJpaRepository.flush();

        List<DailyPrice> before = entityManager.createQuery("select p from DailyPrice p where p.tradeDate = "
                + "(select max(q.tradeDate) from DailyPrice q where q.stockId = p.stockId)", DailyPrice.class).getResultList();
        List<DailyPrice> now = repository.findLatestForEachStock();

        assertEquals(7, now.size());
        assertEquals(before.stream().map(DailyPrice::getId).sorted().toList(), now.stream().map(DailyPrice::getId).sorted().toList());
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 99), now.stream().map(DailyPrice::getStockId).toList());
        assertEquals(days[3], now.get(1).getTradeDate());
        assertEquals(days[0], now.get(2).getTradeDate());
    }

    @Test
    void latestForEachStockIsEmptyWithoutPrices() {
        assertTrue(repository.findLatestForEachStock().isEmpty());
    }

    @Test
    void theDatabaseRefusesASecondPriceForTheSameStockAndDay() {
        repository.save(new DailyPrice(1, FRIDAY, new BigDecimal("230.5000"), "twelvedata"));

        assertThrows(DataIntegrityViolationException.class, () ->
                dailyPriceJpaRepository.saveAndFlush(new DailyPrice(1, FRIDAY, new BigDecimal("231.0000"), "twelvedata")));
    }
}
