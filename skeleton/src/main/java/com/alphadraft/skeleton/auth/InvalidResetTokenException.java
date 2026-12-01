package com.alphadraft.skeleton.auth;

// The reset link is unknown, already used, or expired. One message for all three, so the link
// reveals nothing about which accounts exist.
public class InvalidResetTokenException extends RuntimeException {

    public InvalidResetTokenException() {
        super("This reset link is invalid or has expired. Ask for a new one.");
    }
}
