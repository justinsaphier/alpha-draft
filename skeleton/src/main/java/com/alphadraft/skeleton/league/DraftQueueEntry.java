package com.alphadraft.skeleton.league;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

// One stock a team would like to draft. position orders the team's queue, lowest first. Rows go away as
// the stocks are drafted, so the table stays small.
@Entity
@Table(name = "league_draft_queue", indexes = {
    @Index(name = "idx_league_draft_queue_team", columnList = "teamId"),
    @Index(name = "idx_league_draft_queue_league", columnList = "leagueId")
})
public class DraftQueueEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false)
    private int leagueId;

    @Column(nullable = false)
    private long teamId;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private int stockId;

    protected DraftQueueEntry() {
    }

    public DraftQueueEntry(int leagueId, long teamId, int position, int stockId) {
        this.leagueId = leagueId;
        this.teamId = teamId;
        this.position = position;
        this.stockId = stockId;
    }

    public int getStockId() { return stockId; }
}
