package com.alphadraft.skeleton.league;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

// A league won: given to the owner of the first-place team when the season completes. The league
// and team names are copied in, so the trophy stays on the winner's profile after the league is deleted.
@Entity
@Table(name = "trophies")
public class Trophy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    // One trophy per league. Not a foreign key: the trophy outlives the league.
    @Column(nullable = false, unique = true)
    private int leagueId;

    @Column(nullable = false)
    private String leagueName;

    @Column(nullable = false)
    private String teamName;

    @Column(nullable = false)
    private String ownerEmail;

    @Column(nullable = false)
    private double points;

    @Column(nullable = false)
    private int seasonMonths;

    @Column(nullable = false)
    private Instant awardedAt;

    protected Trophy() {
    }

    public Trophy(int leagueId, String leagueName, String teamName, String ownerEmail, double points,
                  int seasonMonths, Instant awardedAt) {
        this.leagueId = leagueId;
        this.leagueName = leagueName;
        this.teamName = teamName;
        this.ownerEmail = ownerEmail;
        this.points = points;
        this.seasonMonths = seasonMonths;
        this.awardedAt = awardedAt;
    }

    public long getId() { return id; }
    public int getLeagueId() { return leagueId; }
    public String getLeagueName() { return leagueName; }
    public String getTeamName() { return teamName; }
    public String getOwnerEmail() { return ownerEmail; }
    public double getPoints() { return points; }
    public int getSeasonMonths() { return seasonMonths; }
    public Instant getAwardedAt() { return awardedAt; }
}
