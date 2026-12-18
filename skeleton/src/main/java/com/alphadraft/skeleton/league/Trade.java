package com.alphadraft.skeleton.league;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.BatchSize;

// An offer from one team to another, and what became of it. Each item swaps two stocks in the same
// roster spot, so both rosters stay complete.
@Entity
@Table(name = "league_trades", indexes = @Index(name = "ix_trades_league_status", columnList = "leagueId, status"))
public class Trade {

    // One spot: what the proposer gives and what it gets back.
    @Embeddable
    public static class Item {
        @Column(nullable = false)
        private int spotId;
        @Column(nullable = false)
        private int giveStockId;
        @Column(nullable = false)
        private String giveTicker;
        @Column(nullable = false)
        private int getStockId;
        @Column(nullable = false)
        private String getTicker;

        protected Item() {
        }

        public Item(RosterSlot give, RosterSlot get) {
            this.spotId = give.getSpotId();
            this.giveStockId = give.getStockId();
            this.giveTicker = give.getTicker();
            this.getStockId = get.getStockId();
            this.getTicker = get.getTicker();
        }

        public int getSpotId() { return spotId; }
        public int getGiveStockId() { return giveStockId; }
        public String getGiveTicker() { return giveTicker; }
        public int getGetStockId() { return getStockId; }
        public String getGetTicker() { return getTicker; }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false)
    private int leagueId;

    @Column(nullable = false)
    private long fromTeamId;

    @Column(nullable = false)
    private long toTeamId;

    // A TradeStatus, kept as text so a status added later needs no change to the table.
    @Column(nullable = false, length = 20)
    private String status;

    @Column(length = 300)
    private String message;

    // Why the offer ended, or a bot's reason for its answer.
    @Column(length = 500)
    private String reason;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant expiresAt;

    // The month whose calls were open when the offer was made. Once it locks, the offer is over.
    @Column(nullable = false)
    private int offeredForMonth;

    // When the offer was answered, withdrawn, vetoed or completed.
    private Instant decidedAt;

    // Set while (and after) an accepted trade is in review.
    private Instant reviewEndsAt;

    // The first month the new rosters count. Fixed when the trade is accepted.
    private Integer effectiveMonth;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "league_trade_items", joinColumns = @JoinColumn(name = "tradeId"))
    @OrderBy("spotId")
    @BatchSize(size = 100)
    private List<Item> items = new ArrayList<>();

    protected Trade() {
    }

    public Trade(int leagueId, long fromTeamId, long toTeamId, List<Item> items, String message, Instant createdAt,
                 Instant expiresAt, int offeredForMonth) {
        this.leagueId = leagueId;
        this.fromTeamId = fromTeamId;
        this.toTeamId = toTeamId;
        this.items = new ArrayList<>(items);
        this.message = message;
        this.status = TradeStatus.PROPOSED.name();
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.offeredForMonth = offeredForMonth;
    }

    void end(TradeStatus status, String reason, Instant at) {
        this.status = status.name();
        this.reason = reason;
        this.decidedAt = at;
    }

    void accept(int effectiveMonth, Instant reviewEndsAt, Instant at) {
        this.status = TradeStatus.ACCEPTED.name();
        this.effectiveMonth = effectiveMonth;
        this.reviewEndsAt = reviewEndsAt;
        this.decidedAt = at;
    }

    void execute(int effectiveMonth, Instant at) {
        this.status = TradeStatus.EXECUTED.name();
        this.effectiveMonth = effectiveMonth;
        this.decidedAt = at;
    }

    void explain(String reason) {
        this.reason = reason;
    }

    public boolean involvesTeam(long teamId) {
        return fromTeamId == teamId || toTeamId == teamId;
    }

    public boolean involvesStock(int stockId) {
        return items.stream().anyMatch(item -> item.getGiveStockId() == stockId || item.getGetStockId() == stockId);
    }

    public long getId() { return id; }
    public int getLeagueId() { return leagueId; }
    public long getFromTeamId() { return fromTeamId; }
    public long getToTeamId() { return toTeamId; }
    public TradeStatus getStatus() { return TradeStatus.valueOf(status); }
    public String getMessage() { return message; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public int getOfferedForMonth() { return offeredForMonth; }
    public Instant getDecidedAt() { return decidedAt; }
    public Instant getReviewEndsAt() { return reviewEndsAt; }
    public Integer getEffectiveMonth() { return effectiveMonth; }
    public List<Item> getItems() { return items; }
}
