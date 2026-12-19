package com.alphadraft.skeleton.research;

import org.springframework.http.HttpStatus;

// A stock page request that cannot be answered. The message is shown to the player as is.
public class ResearchException extends RuntimeException {

    private final HttpStatus status;

    public ResearchException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
