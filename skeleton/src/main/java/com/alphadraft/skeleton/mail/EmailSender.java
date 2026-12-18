package com.alphadraft.skeleton.mail;

// One way of sending email: an SMTP server, a provider's HTTPS API, or only the log. Throws
// EmailSendException when the message was not accepted. Callers use EmailOutbox, which sends in the
// background and tries again after a temporary failure.
public interface EmailSender {

    void send(EmailMessage message);

    // For the startup log, e.g. "Brevo".
    String name();
}
