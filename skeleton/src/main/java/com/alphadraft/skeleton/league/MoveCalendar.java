package com.alphadraft.skeleton.league;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Component;

// When roster moves are allowed and which month they count from. A move always counts from a month
// whose calls are still open, so the live month and every past month keep the rosters they had.
@Component
public class MoveCalendar {

    static final ZoneId MARKET_ZONE = ZoneId.of("America/New_York");
    static final Duration OFFER_LIFE = Duration.ofHours(72);
    static final Duration REVIEW = Duration.ofHours(24);
    static final Duration WAIVERS = Duration.ofHours(48);

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US);

    // open says whether the move is allowed now; if not, reason says why. month is the season month it
    // would count from, locksAt when that month starts, and deadline when the league's trading ends.
    public record Window(boolean open, String reason, Integer month, String label, Instant locksAt, Instant deadline) {

        static Window closed(String reason, Instant deadline) {
            return new Window(false, reason, null, null, null, deadline);
        }
    }

    private final Clock clock;

    public MoveCalendar(Clock clock) {
        this.clock = clock;
    }

    public Instant now() {
        return clock.instant();
    }

    // A month's calls lock when it starts in New York. (The app closes the old month that evening, once
    // the last prices are in; until then the next month is still open.)
    public static Instant locksAt(League league, int month) {
        String first = league.getFirstMonth();
        YearMonth start = first == null ? YearMonth.of(2026, 12) : YearMonth.parse(first);
        return start.plusMonths(month).atDay(1).atStartOfDay(MARKET_ZONE).toInstant();
    }

    // Trades must count by the second-to-last month, so nobody can hand a rival the title at the end.
    static int lastTradeMonth(League league) {
        return league.getSeasonMonths() - 2;
    }

    public Window trades(League league, boolean reviewed) {
        if (league.getSeasonMonths() <= 2) {
            return Window.closed("Seasons of two months or fewer have no trading.", null);
        }
        Instant deadline = locksAt(league, lastTradeMonth(league));
        int open = CallService.upcomingMonth(league);
        if (open < 0) {
            return Window.closed(league.getStatus() == LeagueStatus.COMPLETE
                    ? "The season is over, so trading is closed." : "Trading opens once the draft is over.", deadline);
        }
        if (open > lastTradeMonth(league)) {
            return Window.closed("Trades closed on " + day(deadline) + ".", deadline);
        }
        // A review that would run past the lock pushes the trade to the month after.
        int month = reviewed && !now().plus(REVIEW).isBefore(locksAt(league, open)) ? open + 1 : open;
        if (month > lastTradeMonth(league)) {
            return Window.closed("It is too late to trade: the 24-hour review would end after the "
                    + day(deadline) + " deadline.", deadline);
        }
        return new Window(true, null, month, CallService.label(league, month), locksAt(league, month), deadline);
    }

    public Window pickups(League league) {
        int open = CallService.upcomingMonth(league);
        if (open < 0) {
            return Window.closed(league.getStatus() == LeagueStatus.COMPLETE
                    ? "The season is over, so rosters are final." : "Add / drop opens once the draft is over.", null);
        }
        if (open >= league.getSeasonMonths()) {
            return Window.closed("The last month is live, so rosters are final.", null);
        }
        return new Window(true, null, open, CallService.label(league, open), locksAt(league, open), null);
    }

    // Offers lapse after 72 hours, or when the open month's calls lock if that is sooner.
    Instant offerExpiry(League league) {
        Instant latest = now().plus(OFFER_LIFE);
        Instant lock = locksAt(league, CallService.upcomingMonth(league));
        return lock.isAfter(now()) && lock.isBefore(latest) ? lock : latest;
    }

    static String day(Instant at) {
        return DAY.format(at.atZone(MARKET_ZONE));
    }

    static String time(Instant at) {
        return TIME.format(at.atZone(MARKET_ZONE)) + " ET";
    }
}
