package com.alphadraft.skeleton.league;

import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// One league's trade and pickup rules.
@Service
public class TradeSettingsService {

    public record View(boolean reviewEnabled, boolean botsTrade, int addsPerMonth, int maxAddsPerMonth,
                       Instant tradeDeadline, boolean tradingAllowed, boolean canEdit) {
    }

    private final TradeSettingsRepository settings;
    private final LeagueService league;

    public TradeSettingsService(TradeSettingsRepository settings, LeagueService league) {
        this.settings = settings;
        this.league = league;
    }

    public TradeSettings of(int leagueId) {
        return settings.findById(leagueId).orElseGet(() -> new TradeSettings(leagueId));
    }

    public View view(int leagueId, boolean canEdit) {
        League current = league.league(leagueId);
        TradeSettings rules = of(leagueId);
        boolean trading = current.getSeasonMonths() > 2;
        return new View(rules.isReviewEnabled(), rules.isBotsTrade(), rules.getAddsPerMonth(), TradeSettings.MAX_ADDS,
                trading ? MoveCalendar.locksAt(current, MoveCalendar.lastTradeMonth(current)) : null, trading, canEdit);
    }

    // A value left out (null) stays as it is. Trades already in review finish their review.
    @Transactional
    public void update(int leagueId, Boolean reviewEnabled, Boolean botsTrade, Integer addsPerMonth) {
        league.league(leagueId);
        TradeSettings rules = of(leagueId);
        boolean review = reviewEnabled == null ? rules.isReviewEnabled() : reviewEnabled;
        boolean bots = botsTrade == null ? rules.isBotsTrade() : botsTrade;
        int adds = addsPerMonth == null ? rules.getAddsPerMonth() : addsPerMonth;
        if (adds < 0 || adds > TradeSettings.MAX_ADDS) {
            throw new LeagueException(HttpStatus.BAD_REQUEST,
                    "A team can have between 0 and " + TradeSettings.MAX_ADDS + " adds a month.");
        }
        rules.update(review, bots, adds);
        settings.save(rules);
        league.log(leagueId, "SETTINGS", "Trade rules: " + (review ? "24-hour commissioner review" : "no review") + ", "
                + (bots ? "bots trade" : "bots don't trade") + ", " + adds + (adds == 1 ? " add" : " adds") + " a month");
    }
}
