package com.alphadraft.skeleton.league;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// How one league runs trades and pickups. A league without a row uses the defaults, so nothing has
// to be filled in for leagues from before there were trades.
@Entity
@Table(name = "league_trade_settings")
public class TradeSettings {

    public static final int DEFAULT_ADDS = 1;
    public static final int MAX_ADDS = 3;

    @Id
    private int leagueId;

    // Accepted trades wait 24 hours, during which the commissioner can veto them.
    @Column(nullable = false)
    private boolean reviewEnabled;

    @Column(nullable = false)
    private boolean botsTrade = true;

    // Free agents a team may add for each month, 0 to 3. Trades do not count.
    @Column(nullable = false)
    private int addsPerMonth = DEFAULT_ADDS;

    protected TradeSettings() {
    }

    public TradeSettings(int leagueId) {
        this.leagueId = leagueId;
    }

    void update(boolean reviewEnabled, boolean botsTrade, int addsPerMonth) {
        this.reviewEnabled = reviewEnabled;
        this.botsTrade = botsTrade;
        this.addsPerMonth = addsPerMonth;
    }

    public int getLeagueId() { return leagueId; }
    public boolean isReviewEnabled() { return reviewEnabled; }
    public boolean isBotsTrade() { return botsTrade; }
    public int getAddsPerMonth() { return addsPerMonth; }
}
