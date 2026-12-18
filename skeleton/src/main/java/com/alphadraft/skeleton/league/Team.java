package com.alphadraft.skeleton.league;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

// A team in one league: a player's team (ownerEmail set) or a bot team (bot = true). A player can
// have one team in each league.
@Entity
@Table(name = "league_teams", uniqueConstraints = @UniqueConstraint(columnNames = {"leagueId", "ownerEmail"}))
public class Team {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    // Nullable in the database only so rows from before multiple leagues can be moved over on startup.
    private Integer leagueId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "leagueId", insertable = false, updatable = false)
    private League league;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String color;

    // The signed-in player who owns the team. Null for bots. Never sent to other players.
    private String ownerEmail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TeamStatus status;

    @Column(nullable = false)
    private boolean bot;

    @Column(nullable = false)
    private Instant requestedAt;

    protected Team() {
    }

    public Team(int leagueId, String name, String color, String ownerEmail, TeamStatus status, boolean bot,
                Instant requestedAt) {
        this.leagueId = leagueId;
        this.name = name;
        this.color = color;
        this.ownerEmail = ownerEmail;
        this.status = status;
        this.bot = bot;
        this.requestedAt = requestedAt;
    }

    public long getId() { return id; }
    public int getLeagueId() { return leagueId == null ? League.LEGACY_ID : leagueId; }
    public League getLeague() { return league; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public String getOwnerEmail() { return ownerEmail; }
    public TeamStatus getStatus() { return status; }
    public void setStatus(TeamStatus status) { this.status = status; }
    public boolean isBot() { return bot; }
    public Instant getRequestedAt() { return requestedAt; }
}
