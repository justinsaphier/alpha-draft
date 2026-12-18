package com.alphadraft.skeleton.league;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// One stock in one team's roster spot for a run of season months. A trade or a pickup never edits
// history: it ends the old row and starts a new one from the month it takes effect. The draft board
// (DraftPick) stays exactly as drafted. Plain ids and no foreign keys, as with the other tables that
// point at stocks; RosterData clears the rows when a league is deleted.
@Entity
@Table(name = "league_roster_slots",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_roster_slot_stock", columnNames = {"leagueId", "stockId", "fromMonth"}),
                @UniqueConstraint(name = "uk_roster_slot_spot", columnNames = {"teamId", "spotId", "fromMonth"})},
        indexes = @Index(name = "ix_roster_slots_league", columnList = "leagueId"))
public class RosterSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false)
    private int leagueId;

    @Column(nullable = false)
    private long teamId;

    @Column(nullable = false)
    private int spotId;

    @Column(nullable = false)
    private int stockId;

    @Column(nullable = false)
    private String ticker;

    // The first season month (0-based) this stock counts for the team.
    @Column(nullable = false)
    private int fromMonth;

    // The last month it counts, or null while the team still holds it.
    private Integer toMonth;

    protected RosterSlot() {
    }

    public RosterSlot(int leagueId, long teamId, int spotId, int stockId, String ticker, int fromMonth) {
        this.leagueId = leagueId;
        this.teamId = teamId;
        this.spotId = spotId;
        this.stockId = stockId;
        this.ticker = ticker;
        this.fromMonth = fromMonth;
    }

    public boolean isActiveIn(int month) {
        return fromMonth <= month && (toMonth == null || toMonth >= month);
    }

    // Still held: not traded away or dropped, even if the change only counts from a later month.
    public boolean isOpen() {
        return toMonth == null;
    }

    void endAfter(int month) {
        this.toMonth = month;
    }

    public long getId() { return id; }
    public int getLeagueId() { return leagueId; }
    public long getTeamId() { return teamId; }
    public int getSpotId() { return spotId; }
    public int getStockId() { return stockId; }
    public String getTicker() { return ticker; }
    public int getFromMonth() { return fromMonth; }
    public Integer getToMonth() { return toMonth; }
}
