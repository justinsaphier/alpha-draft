package com.alphadraft.skeleton.research;

import java.math.BigDecimal;
import java.time.LocalDate;

// The rules every return on the stock pages follows, so the pool's table and a stock's own page always
// agree. A return compares the latest close with the last close on or before the day the period
// started: 1W is seven days back, 1M and 3M are calendar months, and YTD starts from last year's final
// close. Returns are percentages (6.2 means +6.2%). When the stored prices do not reach back far
// enough there is no return, rather than one measured over a shorter time than its label says.
final class Returns {

    // A long weekend leaves at most four days between closes. Ten also covers a few missed runs.
    static final int MAX_GAP_DAYS = 10;

    private Returns() {
    }

    static LocalDate weekStart(LocalDate latest) {
        return latest.minusWeeks(1);
    }

    static LocalDate monthStart(LocalDate latest) {
        return latest.minusMonths(1);
    }

    static LocalDate threeMonthStart(LocalDate latest) {
        return latest.minusMonths(3);
    }

    static LocalDate yearStart(LocalDate latest) {
        return latest.withDayOfYear(1).minusDays(1);
    }

    // Whether a close from found may stand in for the day a period starts.
    static boolean reaches(LocalDate found, LocalDate wanted) {
        return found != null && !found.isAfter(wanted) && !found.isBefore(wanted.minusDays(MAX_GAP_DAYS));
    }

    static Double percent(BigDecimal from, BigDecimal to) {
        if (from == null || to == null || from.signum() <= 0) {
            return null;
        }
        return round((to.doubleValue() / from.doubleValue() - 1) * 100);
    }

    static double round(double value) {
        return Math.round(value * 10_000) / 10_000.0;
    }
}
