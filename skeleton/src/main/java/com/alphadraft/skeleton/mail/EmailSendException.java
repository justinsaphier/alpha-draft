package com.alphadraft.skeleton.mail;

// An email that was not accepted. temporary is true when trying again may work (a timeout, a busy
// provider), false when it will not (a wrong key, an unverified sender). The message is safe to log: it
// never holds the API key.
public class EmailSendException extends RuntimeException {

    private final boolean temporary;

    public EmailSendException(String message, boolean temporary) {
        super(message);
        this.temporary = temporary;
    }

    public boolean isTemporary() {
        return temporary;
    }
}
