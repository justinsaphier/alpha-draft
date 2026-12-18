package com.alphadraft.skeleton.mail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

// MAIL_PROVIDER picks the sender, and a setup mistake sends nothing instead of stopping the app.
class MailConfigTest {

    private static EmailSender choose(String provider, String from, String brevoKey, String resendKey, String smtpHost) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        if (!smtpHost.isEmpty()) {
            beans.addBean("mail", new JavaMailSenderImpl());
        }
        return MailConfig.choose(settings(provider, from, brevoKey, resendKey, smtpHost),
                beans.getBeanProvider(JavaMailSender.class));
    }

    private static MailConfig.Settings settings(String provider, String from, String brevoKey, String resendKey, String smtpHost) {
        return new MailConfig.Settings(provider, from, "Alpha Draft", brevoKey, "http://127.0.0.1:9", resendKey,
                "http://127.0.0.1:9", smtpHost, "https://site.example", false);
    }

    @Test
    void theProviderSettingChoosesTheSender() {
        assertInstanceOf(BrevoEmailSender.class, choose("brevo", "me@example.com", "key", "", ""));
        assertInstanceOf(ResendEmailSender.class, choose("resend", "me@example.com", "", "key", ""));
        assertInstanceOf(SmtpEmailSender.class, choose("smtp", "me@example.com", "", "", "smtp.example.com"));
        assertEquals("the log", choose("log", "", "key", "key", "smtp.example.com").name());
    }

    @Test
    void withoutOneItFollowsWhatIsConfigured() {
        assertInstanceOf(BrevoEmailSender.class, choose("", "me@example.com", "key", "", "smtp.example.com"));
        assertInstanceOf(SmtpEmailSender.class, choose("", "", "", "", "smtp.example.com"));
        assertEquals("nothing", choose("", "", "", "", "").name());
    }

    @Test
    void aMistakeSendsNothing() {
        assertEquals("nothing", choose("brevo", "me@example.com", "", "", "").name(), "no key");
        assertEquals("nothing", choose("brevo", "", "key", "", "").name(), "no sender address");
        assertEquals("nothing", choose("resend", "me@example.com", "", "", "").name());
        assertEquals("nothing", choose("smtp", "me@example.com", "", "", "").name());
        assertEquals("nothing", choose("bravo", "me@example.com", "key", "", "").name());
    }

    @Test
    void theSettingsNeverPrintAKey() {
        assertFalse(settings("brevo", "me@example.com", "top-secret", "other-secret", "").toString().contains("secret"));
    }
}
