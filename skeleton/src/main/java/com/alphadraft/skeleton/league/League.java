package com.alphadraft.skeleton.league;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;

// One league. There can be any number; each has its own teams, draft, calls, prices and log.
// Settings the commissioner controls plus the season's progress.
@Entity
@Table(name = "leagues")
public class League {

    // The league that existed before there could be several. Old rows without a league belong to it.
    public static final int LEGACY_ID = 1;
    public static final int DEFAULT_SEASON_MONTHS = 3;
    public static final String DEFAULT_NAME = "Alpha Draft League";
    public static final int DEFAULT_SIZE = 8;

    // The sequence starts at 2 so it never collides with the legacy league (id 1).
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "leagues_seq")
    @SequenceGenerator(name = "leagues_seq", sequenceName = "leagues_seq", initialValue = 2, allocationSize = 1)
    private Integer id;

    private String name;

    private int leagueSize;

    @Enumerated(EnumType.STRING)
    private LeagueStatus status;

    // When the draft starts on its own. Null means the admin starts it by hand.
    private Instant draftAt;

    // "yyyy-MM" of the first month of the season, e.g. "2026-12".
    private String firstMonth;

    // -1 before the season, otherwise the live month (0..seasonMonths-1).
    private int currentMonth = -1;

    // Seconds a player has to make each draft pick. Null on rows created before the timer existed.
    private Integer pickSeconds;

    // How many months the season runs. Null on rows created before it could be changed (3 months).
    private Integer seasonMonths;

    // The player who runs the league, by account email. Null on leagues made by the site admin or
    // before there were commissioners; the site admin runs those.
    private String commissionerEmail;

    // The code in the league's invite link (see InviteCodes). Null only until startup fills it in on
    // leagues created before invites existed.
    @Column(unique = true, length = 16)
    private String inviteCode;

    protected League() {
    }

    public League(String name, int leagueSize, LeagueStatus status) {
        this.name = name;
        this.leagueSize = leagueSize;
        this.status = status;
    }

    public int getId() { return id == null ? 0 : id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getLeagueSize() { return leagueSize; }
    public void setLeagueSize(int leagueSize) { this.leagueSize = leagueSize; }
    public LeagueStatus getStatus() { return status; }
    public void setStatus(LeagueStatus status) { this.status = status; }
    public Instant getDraftAt() { return draftAt; }
    public void setDraftAt(Instant draftAt) { this.draftAt = draftAt; }
    public String getFirstMonth() { return firstMonth; }
    public void setFirstMonth(String firstMonth) { this.firstMonth = firstMonth; }
    public int getPickSeconds() { return pickSeconds == null ? 90 : pickSeconds; }
    public void setPickSeconds(int pickSeconds) { this.pickSeconds = pickSeconds; }
    public int getCurrentMonth() { return currentMonth; }
    public void setCurrentMonth(int currentMonth) { this.currentMonth = currentMonth; }
    public String getCommissionerEmail() { return commissionerEmail; }
    public void setCommissionerEmail(String email) { this.commissionerEmail = email == null ? null : email.toLowerCase(); }
    public boolean isRunBy(String email) { return commissionerEmail != null && commissionerEmail.equalsIgnoreCase(email); }
    public String getInviteCode() { return inviteCode; }
    public void setInviteCode(String inviteCode) { this.inviteCode = inviteCode; }
    public int getSeasonMonths() { return seasonMonths == null ? DEFAULT_SEASON_MONTHS : seasonMonths; }
    public void setSeasonMonths(int seasonMonths) { this.seasonMonths = seasonMonths; }
}
