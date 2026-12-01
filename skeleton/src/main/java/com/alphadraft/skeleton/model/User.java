package com.alphadraft.skeleton.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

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

    public void changePasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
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
