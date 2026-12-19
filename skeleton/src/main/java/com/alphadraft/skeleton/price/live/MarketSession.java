package com.alphadraft.skeleton.price.live;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

// The US stock market's session at a moment, in New York time, weekdays only:
//   PRE 4:00-9:30, REGULAR 9:30-16:00, POST 16:00-20:00, CLOSED otherwise.
// Exchange holidays are not modelled, so a holiday reads as a normal weekday. The frontend's
// utils/market.js uses the same hours.
public enum MarketSession {
    PRE, REGULAR, POST, CLOSED;

    public static final ZoneId NEW_YORK = ZoneId.of("America/New_York");

    private static final int PRE_MARKET = 4 * 60;
    private static final int OPEN = 9 * 60 + 30;
    private static final int CLOSE = 16 * 60;
    private static final int AFTER_HOURS_END = 20 * 60;

    public static MarketSession at(Instant instant) {
        ZonedDateTime local = instant.atZone(NEW_YORK);
        DayOfWeek day = local.getDayOfWeek();
        if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
            return CLOSED;
        }
        int minute = local.getHour() * 60 + local.getMinute();
        if (minute >= OPEN && minute < CLOSE) {
            return REGULAR;
        }
        if (minute >= PRE_MARKET && minute < OPEN) {
            return PRE;
        }
        if (minute >= CLOSE && minute < AFTER_HOURS_END) {
            return POST;
        }
        return CLOSED;
    }
}
