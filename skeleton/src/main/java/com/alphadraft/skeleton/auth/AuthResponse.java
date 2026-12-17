package com.alphadraft.skeleton.auth;

import com.alphadraft.skeleton.model.Role;

// Returned after a successful sign-up, sign-in, token refresh or password change. userId opens the
// player's public profile (/users/{id}). Never includes the password or its hash.
public record AuthResponse(String token, String email, Role role, long userId) {
}
