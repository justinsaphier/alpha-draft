package com.alphadraft.skeleton.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

// Stored in the "users" table. The password is kept only as a BCrypt hash.
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    // Profile, shown to other players. All optional.
    // The name other players see. Blank means "Player <id>"; the email is never shown to others.
    @Column(length = 40)
    private String displayName;

    // A few sentences about the player.
    @Column(length = 1000)
    private String bio;

    // Qualifications and experience, e.g. "CFA charterholder, 6 years in equity research".
    @Column(length = 300)
    private String credentials;

    // When the password last changed. Sign-in tokens issued before this moment no longer work. Always
    // a whole second (tokens carry whole seconds). Null if the password never changed, including on
    // rows from before this column existed.
    private Instant credentialsChangedAt;

    // Required by JPA. Application code uses the constructor below.
    protected User() {
    }

    public User(String email, String passwordHash, Role role) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    public long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    // Sets a new password and retires every token issued until now. Tokens carry whole seconds, so the
    // change is dated at the start of the next second: no older token can share that second, and
    // TokenService never dates a new token before it. Two changes in one second still move it forward.
    public void changePasswordHash(String passwordHash, Instant now) {
        this.passwordHash = passwordHash;
        Instant next = now.truncatedTo(ChronoUnit.SECONDS).plusSeconds(1);
        if (credentialsChangedAt != null && !next.isAfter(credentialsChangedAt)) {
            next = credentialsChangedAt.plusSeconds(1);
        }
        this.credentialsChangedAt = next;
    }

    public Instant getCredentialsChangedAt() {
        return credentialsChangedAt;
    }

    // False for a token issued before the last password change (or with no issue time when the password
    // has changed). Every token is accepted while the password has never changed.
    public boolean acceptsTokenIssuedAt(Instant issuedAt) {
        return credentialsChangedAt == null || (issuedAt != null && !issuedAt.isBefore(credentialsChangedAt));
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getBio() {
        return bio;
    }

    public String getCredentials() {
        return credentials;
    }

    public void updateProfile(String displayName, String bio, String credentials) {
        this.displayName = displayName;
        this.bio = bio;
        this.credentials = credentials;
    }

    // The name to show other players.
    public String publicName() {
        return displayName == null || displayName.isBlank() ? "Player " + id : displayName;
    }

    // Used only by AdminAccountSeeder to turn the configured account into the admin.
    public void promoteToAdmin() {
        this.role = Role.ADMIN;
    }
}
