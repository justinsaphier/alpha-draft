package com.alphadraft.skeleton.league;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

// One message on a league's board. The body is plain text: it is stored as typed and must always be
// shown as text, never as HTML.
@Entity
@Table(name = "league_messages", indexes = @Index(name = "idx_league_messages_league", columnList = "leagueId, id"))
public class LeagueMessage {

    public static final int MAX_BODY = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false)
    private int leagueId;

    // The team that wrote it.
    @Column(nullable = false)
    private long teamId;

    @Column(nullable = false, length = MAX_BODY)
    private String body;

    @Column(nullable = false)
    private Instant createdAt;

    protected LeagueMessage() {
    }

    public LeagueMessage(int leagueId, long teamId, String body, Instant createdAt) {
        this.leagueId = leagueId;
        this.teamId = teamId;
        this.body = body;
        this.createdAt = createdAt;
    }

    public long getId() { return id; }
    public int getLeagueId() { return leagueId; }
    public long getTeamId() { return teamId; }
    public String getBody() { return body; }
    public Instant getCreatedAt() { return createdAt; }
}
