package com.alphadraft.skeleton.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Sends nothing. With MAIL_PROVIDER=log the whole message goes to the log, links included, so a reset
// link can be followed while developing. When no provider is configured at all, only the recipient and
// subject are logged: a production log must not collect working reset links.
public class LogEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LogEmailSender.class);

    private final boolean wholeMessage;

    public LogEmailSender(boolean wholeMessage) {
        this.wholeMessage = wholeMessage;
    }

    @Override
    public void send(EmailMessage message) {
        if (wholeMessage) {
            log.info("Email to {} (logged, not sent)\nSubject: {}\n{}", message.to(), message.subject(), message.text());
        } else {
            log.info("Email not sent (no mail provider configured) to {}: {}", message.to(), message.subject());
        }
    }

    @Override
    public String name() {
        return wholeMessage ? "the log" : "nothing";
    }
}
