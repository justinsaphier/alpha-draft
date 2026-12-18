package com.alphadraft.skeleton.price.live;

import org.springframework.http.HttpStatus;

// A live-price request that cannot be served, with the status to answer and a message for the
// person: bad symbols (400), too many streams for one user (429) or for the server (503).
public class LiveRequestException extends RuntimeException {

    private final HttpStatus status;

    public LiveRequestException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
