package com.alphadraft.skeleton.league;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

// The league's record of roster moves. A PICKUP is one add with the drop that made room for it; a
// TRADE or VETO points at the trade, which holds the stocks. Pickups also say when a dropped stock's
// waivers end and how many adds a team has used.
@Entity
@Table(name = "league_transactions", indexes = @Index(name = "ix_transactions_league_at", columnList = "leagueId, at"))
public class LeagueTransaction {

    public static final String TRADE = "TRADE";
    public static final String PICKUP = "PICKUP";
    public static final String VETO = "VETO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false)
    private int leagueId;

    @Column(nullable = false)
    private Instant at;

    @Column(nullable = false, length = 20)
    private String type;

    @Column(nullable = false)
    private long teamId;

    private Long otherTeamId;

    private Long tradeId;

    // The first season month the move counts.
    @Column(nullable = false)
    private int effectiveMonth;

    private Integer spotId;
    private Integer addStockId;
    private String addTicker;
    private Integer dropStockId;
    private String dropTicker;
    private Boolean viaWaivers;

    protected LeagueTransaction() {
    }

    static LeagueTransaction ofTrade(String type, Trade trade, int effectiveMonth, Instant at) {
        LeagueTransaction entry = new LeagueTransaction();
        entry.leagueId = trade.getLeagueId();
        entry.at = at;
        entry.type = type;
        entry.teamId = trade.getFromTeamId();
        entry.otherTeamId = trade.getToTeamId();
        entry.tradeId = trade.getId();
        entry.effectiveMonth = effectiveMonth;
        return entry;
    }

    static LeagueTransaction pickup(int leagueId, RosterSlot drop, int addStockId, String addTicker, int effectiveMonth,
                                    boolean viaWaivers, Instant at) {
        LeagueTransaction entry = new LeagueTransaction();
        entry.leagueId = leagueId;
        entry.at = at;
        entry.type = PICKUP;
        entry.teamId = drop.getTeamId();
        entry.effectiveMonth = effectiveMonth;
        entry.spotId = drop.getSpotId();
        entry.addStockId = addStockId;
        entry.addTicker = addTicker;
        entry.dropStockId = drop.getStockId();
        entry.dropTicker = drop.getTicker();
        entry.viaWaivers = viaWaivers;
        return entry;
    }

    public long getId() { return id; }
    public int getLeagueId() { return leagueId; }
    public Instant getAt() { return at; }
    public String getType() { return type; }
    public long getTeamId() { return teamId; }
    public Long getOtherTeamId() { return otherTeamId; }
    public Long getTradeId() { return tradeId; }
    public int getEffectiveMonth() { return effectiveMonth; }
    public Integer getSpotId() { return spotId; }
    public Integer getAddStockId() { return addStockId; }
    public String getAddTicker() { return addTicker; }
    public Integer getDropStockId() { return dropStockId; }
    public String getDropTicker() { return dropTicker; }
    public boolean isViaWaivers() { return Boolean.TRUE.equals(viaWaivers); }
}
