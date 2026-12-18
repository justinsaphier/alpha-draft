package com.alphadraft.skeleton.league;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Looks every few minutes for players who need a nudge: a draft within the hour, and calls that lock
// within a day and have not been sent. Each reminder carries a one-time key, so running often (or again
// after a restart) reminds nobody twice.
@Component
public class LeagueReminders {

    static final Duration DRAFT_NOTICE = Duration.ofHours(1);
    static final Duration CALLS_NOTICE = Duration.ofHours(24);

    private static final Logger log = LoggerFactory.getLogger(LeagueReminders.class);
    private static final ZoneId MARKET_ZONE = ZoneId.of("America/New_York");

    private final LeagueService leagues;
    private final CallSheetRepository sheets;
    private final LeagueNotifications notifications;
    private final Clock clock;

    public LeagueReminders(LeagueService leagues, CallSheetRepository sheets, LeagueNotifications notifications, Clock clock) {
        this.leagues = leagues;
        this.sheets = sheets;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "${app.league.reminder-check-ms:300000}", fixedDelayString = "${app.league.reminder-check-ms:300000}")
    public void remind() {
        Instant now = clock.instant();
        for (League league : leagues.all()) {
            try {
                remindAboutDraft(league, now);
                remindAboutCalls(league, now);
            } catch (RuntimeException e) {
                log.warn("{}: reminders failed: {}", league.getName(), e.getMessage());
            }
        }
    }

    private void remindAboutDraft(League league, Instant now) {
        if (league.getStatus() != LeagueStatus.REGISTRATION || !isWithin(league.getDraftAt(), now, DRAFT_NOTICE)) {
            return;
        }
        for (Team team : leagues.teamsWithStatus(league.getId(), TeamStatus.ACCEPTED)) {
            notifications.draftStartsSoon(league.getName(), team, league.getDraftAt());
        }
    }

    private void remindAboutCalls(League league, Instant now) {
        int month = CallService.upcomingMonth(league);
        if (!CallService.isOpen(league, month) || league.getFirstMonth() == null) {
            return;
        }
        Instant locks = LeagueService.parseMonth(league.getFirstMonth()).plusMonths(month).atDay(1)
                .atStartOfDay(MARKET_ZONE).toInstant();
        if (!isWithin(locks, now, CALLS_NOTICE)) {
            return;
        }
        for (Team team : leagues.teamsWithStatus(league.getId(), TeamStatus.ACCEPTED)) {
            boolean sent = sheets.findByTeamIdAndMonthIndex(team.getId(), month).map(CallSheet::isSubmitted).orElse(false);
            if (!sent) {
                notifications.callsDue(league.getName(), team, CallService.label(league, month), month);
            }
        }
    }

    private static boolean isWithin(Instant moment, Instant now, Duration notice) {
        return moment != null && moment.isAfter(now) && !moment.isAfter(now.plus(notice));
    }
}
