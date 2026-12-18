package com.alphadraft.skeleton.auth;

// Body for POST /auth/signup and POST /auth/signin. displayName is optional and only used at sign-up:
// the name other players see, so a new player does not start out as "Player 12".
public record AuthRequest(String email, String password, String displayName) {

    public AuthRequest(String email, String password) {
        this(email, password, null);
    }
}
