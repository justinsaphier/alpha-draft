package com.alphadraft.skeleton.league;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// A team whose owner has asked for its picks to be made the moment it comes on the clock. There is a row
// only while autodraft is on.
@Entity
@Table(name = "league_autodraft_teams")
public class AutodraftTeam {

    @Id
    private long teamId;

    @Column(nullable = false)
    private int leagueId;

    protected AutodraftTeam() {
    }

    public AutodraftTeam(long teamId, int leagueId) {
        this.teamId = teamId;
        this.leagueId = leagueId;
    }

    public long getTeamId() { return teamId; }
}
