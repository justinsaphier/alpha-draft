package com.alphadraft.skeleton.auth;

// A token that cannot be refreshed: invalid or expired, issued before the last password change, or
// for an account that no longer exists. Answered with 401, so the app asks the player to sign in.
public class SessionExpiredException extends RuntimeException {

    public SessionExpiredException() {
        super("Your session has ended. Sign in again.");
    }
}
