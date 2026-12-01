package com.alphadraft.skeleton.profile;

import org.springframework.http.HttpStatus;

// A profile rule (for example "bio too long" or "no such player"). The message is shown as is.
public class ProfileException extends RuntimeException {

    private final HttpStatus status;

    public ProfileException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
