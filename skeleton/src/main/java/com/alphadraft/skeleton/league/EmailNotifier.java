package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.mail.EmailMessage;
import com.alphadraft.skeleton.mail.EmailOutbox;
import com.alphadraft.skeleton.mail.EmailTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

// Emails a message through the provider MailConfig chose. It only queues it: the outbox sends on its own
// thread and logs any failure, so email never slows or breaks the action that caused it. Inside a
// transaction the message waits for the commit, so nobody hears about something that was rolled back.
// Off in the dev profile, where DevLogNotifier writes every email to the log instead.
@Component
@Profile("!dev")
public class EmailNotifier implements Notifier {

    private final EmailOutbox outbox;
    private final String apiUrl;

    public EmailNotifier(EmailOutbox outbox, @Value("${app.backend-url:}") String apiUrl) {
        this.outbox = outbox;
        this.apiUrl = apiUrl.replaceAll("/+$", "");
    }

    @Override
    public void send(String to, String subject, String body) {
        EmailMessage message = EmailTemplate.build(to, subject, body, apiUrl);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    outbox.add(message);
                }
            });
        } else {
            outbox.add(message);
        }
    }
}
