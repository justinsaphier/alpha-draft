package com.alphadraft.skeleton.research;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class RecentActionTest {

    private static final LocalDate LAST = LocalDate.of(2026, 12, 17); // a Thursday

    // A close for every weekday from a day to LAST.
    private static List<ClosePoint> closes(LocalDate from, Function<LocalDate, Double> price) {
        List<ClosePoint> out = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(LAST); day = day.plusDays(1)) {
            if (day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY) {
                out.add(new ClosePoint(day, BigDecimal.valueOf(price.apply(day))));
            }
        }
        return out;
    }

    @Test
    void measuresEachPeriodFromTheLastCloseOnOrBeforeItsFirstDay() {
        // 100 until Nov 17 (one month back), then 110; a 125 peak in the summer.
        RecentAction action = RecentAction.from(closes(LAST.minusDays(380), day -> {
            if (day.equals(LocalDate.of(2026, 7, 1))) {
                return 125.0;
            }
            return day.isAfter(LocalDate.of(2026, 11, 17)) ? 110.0 : 100.0;
        }));

        assertEquals(0, action.week());
        assertEquals(10.0, action.month(), 1e-9);
        assertEquals(10.0, action.threeMonth(), 1e-9);
        assertEquals(10.0, action.ytd(), 1e-9);
        assertTrue(action.fullYear());
        assertEquals(-12.0, action.pctFromHigh(), 1e-9);
        assertEquals("Up 10.0% over the past month and 12.0% below its 52-week high.", action.summary());
    }

    @Test
    void aShortHistoryClaimsNoReturnOrYearItDoesNotHave() {
        RecentAction action = RecentAction.from(closes(LocalDate.of(2026, 12, 1), day -> 50.0 - day.getDayOfMonth()));

        assertNull(action.month());
        assertNull(action.ytd());
        assertFalse(action.fullYear());
        assertEquals(LocalDate.of(2026, 12, 1), action.since());
        assertEquals("Down 17.5% over the past week and at its lowest close since Dec 1.", action.summary());
    }

    @Test
    void countsUpDaysAmongTheLastTen() {
        int[] day = {0};
        RecentAction action = RecentAction.from(closes(LAST.minusDays(30), d -> day[0]++ % 2 == 0 ? 10.0 : 11.0));
        assertEquals(10, action.days());
        assertEquals(5, action.upDays());
    }

    @Test
    void saysSoWhenThereAreNoPricesOrOnlyOne() {
        assertEquals("No closing prices yet.", RecentAction.from(List.of()).summary());
        assertEquals("One closing price so far, from Dec 17.", RecentAction.from(closes(LAST, d -> 5.0)).summary());
    }

    @Test
    void nearTheLowTheLowIsWhatItMentions() {
        RecentAction action = RecentAction.from(closes(LAST.minusDays(380),
                day -> day.isBefore(LocalDate.of(2026, 10, 1)) ? 200.0 : day.equals(LAST) ? 102.0 : 100.0));
        assertEquals("Up 2.0% over the past month and 2.0% above its 52-week low.", action.summary());
    }
}
