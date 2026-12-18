package com.alphadraft.skeleton.research;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

// How a stock has traded lately, worked out from its stored closes. Every return is a percentage,
// and null when the prices do not reach back that far. high and low cover the last 52 weeks, or the
// days since "since" when the stored prices are younger than that (fullYear is false). upDays counts
// the rises among the last "days" trading days.
public record RecentAction(BigDecimal lastClose, LocalDate lastCloseDate, Double week, Double month, Double threeMonth,
                           Double ytd, BigDecimal high, BigDecimal low, Double pctFromHigh, Double pctFromLow,
                           boolean fullYear, LocalDate since, int upDays, int days, String summary) {

    static final String NO_PRICES = "No closing prices yet.";

    private static final int STREAK_DAYS = 10;
    // Below this many percent a move reads as none ("+0.0%").
    private static final double FLAT = 0.05;
    // Within this of the 52-week low, the low is the news rather than the distance from the high.
    private static final double NEAR_LOW = 5;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US);

    // closes: oldest first, reaching back a year and a bit where there is that much.
    static RecentAction from(List<ClosePoint> closes) {
        if (closes.isEmpty()) {
            return new RecentAction(null, null, null, null, null, null, null, null, null, null, false, null, 0, 0, NO_PRICES);
        }
        ClosePoint last = closes.get(closes.size() - 1);
        LocalDate yearAgo = last.date().minusYears(1);
        List<ClosePoint> year = closes.stream().filter(point -> !point.date().isBefore(yearAgo)).toList();
        BigDecimal high = year.stream().map(ClosePoint::close).max(BigDecimal::compareTo).orElseThrow();
        BigDecimal low = year.stream().map(ClosePoint::close).min(BigDecimal::compareTo).orElseThrow();
        boolean fullYear = !closes.get(0).date().isAfter(yearAgo.plusDays(7));
        Double week = since(closes, Returns.weekStart(last.date()), last);
        Double month = since(closes, Returns.monthStart(last.date()), last);
        Double threeMonth = since(closes, Returns.threeMonthStart(last.date()), last);
        Double ytd = since(closes, Returns.yearStart(last.date()), last);
        Double fromHigh = Returns.percent(high, last.close());
        Double fromLow = Returns.percent(low, last.close());
        int days = Math.min(STREAK_DAYS, closes.size() - 1);
        int up = 0;
        for (int i = closes.size() - days; i < closes.size(); i++) {
            if (closes.get(i).close().compareTo(closes.get(i - 1).close()) > 0) {
                up++;
            }
        }
        LocalDate start = year.get(0).date();
        return new RecentAction(last.close(), last.date(), week, month, threeMonth, ytd, high, low, fromHigh, fromLow,
                fullYear, start, up, days, summary(week, month, fromHigh, fromLow, fullYear, start, days, last.date()));
    }

    private static Double since(List<ClosePoint> closes, LocalDate start, ClosePoint last) {
        ClosePoint base = null;
        for (ClosePoint point : closes) {
            if (point.date().isAfter(start)) {
                break;
            }
            base = point;
        }
        return base != null && Returns.reaches(base.date(), start) ? Returns.percent(base.close(), last.close()) : null;
    }

    // One plain sentence, e.g. "Up 6.2% over the past month and 3.0% below its 52-week high."
    private static String summary(Double week, Double month, double fromHigh, double fromLow, boolean fullYear,
                                  LocalDate start, int days, LocalDate last) {
        if (days == 0) {
            return "One closing price so far, from " + DAY.format(last) + ".";
        }
        String level = level(fromHigh, fromLow, fullYear, start);
        if (month != null) {
            return move(month, "over the past month") + " and " + level + ".";
        }
        if (week != null) {
            return move(week, "over the past week") + " and " + level + ".";
        }
        return Character.toUpperCase(level.charAt(0)) + level.substring(1) + ".";
    }

    private static String move(double percent, String period) {
        if (Math.abs(percent) < FLAT) {
            return "Flat " + period;
        }
        return (percent > 0 ? "Up " : "Down ") + oneDecimal(percent) + " " + period;
    }

    private static String level(double fromHigh, double fromLow, boolean fullYear, LocalDate start) {
        String high = fullYear ? "its 52-week high" : "its highest close since " + DAY.format(start);
        String low = fullYear ? "its 52-week low" : "its lowest close since " + DAY.format(start);
        if (fromHigh > -FLAT) {
            return "at " + high;
        }
        if (fromLow < FLAT) {
            return "at " + low;
        }
        if (fromLow <= NEAR_LOW && fromLow < -fromHigh) {
            return oneDecimal(fromLow) + " above " + low;
        }
        return oneDecimal(fromHigh) + " below " + high;
    }

    private static String oneDecimal(double percent) {
        return String.format(Locale.US, "%.1f%%", Math.abs(percent));
    }
}
