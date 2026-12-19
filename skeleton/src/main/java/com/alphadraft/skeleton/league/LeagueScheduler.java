package com.alphadraft.skeleton.league;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import com.alphadraft.skeleton.price.PriceRefreshFinished;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Background work for every league: starts the draft at the admin's draft time, picks for players
// whose timer has run out, starts the season with its first month, and closes a month once its prices are in. A failure in one league is
// logged and does not stop the others.
@Component
public class LeagueScheduler {

    private static final Logger log = LoggerFactory.getLogger(LeagueScheduler.class);
    private static final ZoneId MARKET_ZONE = ZoneId.of("America/New_York");

    private final LeagueService league;
    private final DraftService draft;
    private final SeasonService season;
    private final Clock clock;
    // League id -> the draft time already reported as failing.
    private final Map<Integer, Instant> notStarted = new ConcurrentHashMap<>();

    public LeagueScheduler(LeagueService league, DraftService draft, SeasonService season, Clock clock) {
        this.league = league;
        this.draft = draft;
        this.season = season;
        this.clock = clock;
    }

    // Often, because the players are watching the countdown reach zero. A draft that cannot start (nobody
    // has joined) is reported once, not every time.
    @Scheduled(initialDelayString = "${app.league.draft-check-ms:5000}", fixedDelayString = "${app.league.draft-check-ms:5000}")
    public void startDraftWhenDue() {
        for (League current : league.all()) {
            if (current.getStatus() != LeagueStatus.REGISTRATION || current.getDraftAt() == null
                    || clock.instant().isBefore(current.getDraftAt())) {
                continue;
            }
            try {
                draft.startDraft(current.getId());
                notStarted.remove(current.getId());
                log.info("{}: draft started automatically at the scheduled time", current.getName());
            } catch (RuntimeException e) {
                if (!current.getDraftAt().equals(notStarted.put(current.getId(), current.getDraftAt()))) {
                    log.warn("{}: scheduled draft not started: {}", current.getName(), e.getMessage());
                }
            }
        }
    }

    @Scheduled(initialDelayString = "${app.league.pick-check-ms:5000}", fixedDelayString = "${app.league.pick-check-ms:5000}")
    public void pickForExpiredTimers() {
        for (League current : league.all()) {
            if (current.getStatus() != LeagueStatus.DRAFTING) {
                continue;
            }
            try {
                draft.autoPickExpired(current.getId());
            } catch (RuntimeException e) {
                log.warn("{}: timer pick failed: {}", current.getName(), e.getMessage());
            }
        }
    }

    // Starts each season once its first month has begun (see SeasonService.startIfDue).
    @Scheduled(initialDelayString = "${app.league.season-check-ms:60000}", fixedDelayString = "${app.league.season-check-ms:60000}")
    public void startSeasonWhenDue() {
        for (League current : league.all()) {
            if (current.getStatus() != LeagueStatus.PRESEASON) {
                continue;
            }
            try {
                if (season.startIfDue(current.getId())) {
                    log.info("{}: season started automatically", current.getName());
                }
            } catch (RuntimeException e) {
                log.warn("{}: automatic season start failed: {}", current.getName(), e.getMessage());
            }
        }
    }

    // As soon as the closing prices are in, close any month that is due. The free Render instance is
    // often asleep at 8 PM, so this is the check that usually closes a month; the cron below is a backup.
    @EventListener
    public void onPricesRefreshed(PriceRefreshFinished event) {
        closeMonthWhenDue();
    }

    // Every evening in New York: close each league's live month if it has ended and its prices are current.
    @Scheduled(cron = "${app.league.close-cron:0 0 20 * * *}", zone = "America/New_York")
    public void closeMonthWhenDue() {
        LocalDate today = LocalDate.now(MARKET_ZONE);
        for (League current : league.all()) {
            if (current.getStatus() != LeagueStatus.IN_SEASON) {
                continue;
            }
            try {
                if (season.finalizeIfDue(current.getId(), today)) {
                    log.info("{}: month closed automatically", current.getName());
                }
            } catch (RuntimeException e) {
                log.warn("{}: automatic month close failed: {}", current.getName(), e.getMessage());
            }
        }
    }
}
