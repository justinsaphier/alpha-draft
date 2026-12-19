package com.alphadraft.skeleton.league;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

// A team asking for a stock that is on waivers, and the same-spot stock it would drop. When the
// waivers end, the claim of the team lowest in the standings wins. Claims are private to their team.
@Entity
@Table(name = "league_waiver_claims", indexes = @Index(name = "ix_claims_league_status", columnList = "leagueId, status"))
public class WaiverClaim {

    public static final String PENDING = "PENDING";
    public static final String WON = "WON";
    public static final String LOST = "LOST";
    public static final String CANCELLED = "CANCELLED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false)
    private int leagueId;

    @Column(nullable = false)
    private long teamId;

    @Column(nullable = false)
    private int addStockId;

    @Column(nullable = false)
    private String addTicker;

    @Column(nullable = false)
    private int dropStockId;

    @Column(nullable = false)
    private String dropTicker;

    @Column(nullable = false)
    private Instant placedAt;

    // When the stock's waivers end and the claims are settled.
    @Column(nullable = false)
    private Instant settlesAt;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(length = 300)
    private String reason;

    private Instant settledAt;

    protected WaiverClaim() {
    }

    public WaiverClaim(int leagueId, long teamId, Integer addStockId, String addTicker, RosterSlot drop,
                       Instant placedAt, Instant settlesAt) {
        this.leagueId = leagueId;
        this.teamId = teamId;
        this.addStockId = addStockId;
        this.addTicker = addTicker;
        this.dropStockId = drop.getStockId();
        this.dropTicker = drop.getTicker();
        this.placedAt = placedAt;
        this.settlesAt = settlesAt;
        this.status = PENDING;
    }

    void settle(String status, String reason, Instant at) {
        this.status = status;
        this.reason = reason;
        this.settledAt = at;
    }

    public long getId() { return id; }
    public int getLeagueId() { return leagueId; }
    public long getTeamId() { return teamId; }
    public int getAddStockId() { return addStockId; }
    public String getAddTicker() { return addTicker; }
    public int getDropStockId() { return dropStockId; }
    public String getDropTicker() { return dropTicker; }
    public Instant getPlacedAt() { return placedAt; }
    public Instant getSettlesAt() { return settlesAt; }
    public String getStatus() { return status; }
    public String getReason() { return reason; }
    public Instant getSettledAt() { return settledAt; }
}
