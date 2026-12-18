package com.alphadraft.skeleton.mail;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.javamail.JavaMailSender;

// Chooses how email is sent, from MAIL_PROVIDER: brevo, resend, smtp or log. Left unset, it follows
// whichever key or mail server is set. A setup mistake never stops the app: it logs what is wrong at
// startup and sends nothing. Off in the dev profile, where DevLogNotifier prints every email instead,
// so dev mode cannot send mail even with real keys in the environment.
@Configuration(proxyBeanMethods = false)
@Profile("!dev")
public class MailConfig {

    private static final Logger log = LoggerFactory.getLogger(MailConfig.class);
    private static final List<String> PROVIDERS = List.of("brevo", "resend", "smtp", "log");

    // The MAIL_* settings. The URLs are only changed by tests, which point them at a local server.
    public record Settings(String provider, String from, String fromName, String brevoKey, String brevoUrl,
                           String resendKey, String resendUrl, String smtpHost, String frontendUrl, boolean onRender) {

        @Override
        public String toString() {
            return "Settings[provider=" + provider + "]"; // never the keys
        }
    }

    @Bean
    public EmailSender emailSender(ObjectProvider<JavaMailSender> smtp,
                                   @Value("${app.mail.provider:}") String provider,
                                   @Value("${app.mail.from:}") String from,
                                   @Value("${app.mail.from-name:Alpha Draft}") String fromName,
                                   @Value("${app.mail.brevo.api-key:}") String brevoKey,
                                   @Value("${app.mail.brevo.url:" + BrevoEmailSender.URL + "}") String brevoUrl,
                                   @Value("${app.mail.resend.api-key:}") String resendKey,
                                   @Value("${app.mail.resend.url:" + ResendEmailSender.URL + "}") String resendUrl,
                                   @Value("${spring.mail.host:}") String smtpHost,
                                   @Value("${app.frontend-url:${app.cors.allowed-origin:http://localhost:5173}}") String frontendUrl,
                                   @Value("${RENDER:false}") String render) {
        return choose(new Settings(provider.trim().toLowerCase(), from.trim(), fromName.trim(), brevoKey.trim(), brevoUrl,
                resendKey.trim(), resendUrl, smtpHost.trim(), frontendUrl, "true".equalsIgnoreCase(render)), smtp);
    }

    @Bean(destroyMethod = "close")
    public EmailOutbox emailOutbox(EmailSender sender) {
        return new EmailOutbox(sender);
    }

    static EmailSender choose(Settings settings, ObjectProvider<JavaMailSender> smtp) {
        String provider = settings.provider();
        if (provider.isEmpty()) {
            provider = !settings.brevoKey().isEmpty() ? "brevo" : !settings.resendKey().isEmpty() ? "resend"
                    : !settings.smtpHost().isEmpty() ? "smtp" : "none";
        }
        String problem = problemWith(provider, settings);
        if (problem != null) {
            log.warn("NO EMAIL WILL BE SENT: {} Password resets and league emails need it; see \"Email\" in the README.", problem);
            return new LogEmailSender(false);
        }
        EmailSender sender = switch (provider) {
            case "brevo" -> new BrevoEmailSender(settings.brevoUrl(), settings.brevoKey(), settings.from(), settings.fromName());
            case "resend" -> new ResendEmailSender(settings.resendUrl(), settings.resendKey(), settings.from(), settings.fromName());
            case "smtp" -> smtp.getIfAvailable() == null ? new LogEmailSender(false)
                    : new SmtpEmailSender(smtp.getObject(), settings.from().isEmpty() ? "alphadraft@localhost" : settings.from(),
                            settings.fromName());
            default -> new LogEmailSender(true);
        };
        log.info("Email goes to {}", sender.name());
        if (!"log".equals(provider)) {
            if (settings.frontendUrl().contains("://localhost")) {
                log.warn("Emails will link to {}, which only works on this machine. Set APP_FRONTEND_URL to the site's address.",
                        settings.frontendUrl());
            }
            if ("smtp".equals(provider) && settings.onRender()) {
                log.warn("Render's free plan blocks SMTP, so these emails will time out. Use MAIL_PROVIDER=brevo there.");
            }
        }
        return sender;
    }

    private static String problemWith(String provider, Settings settings) {
        if ("none".equals(provider)) {
            return "no mail provider is set (MAIL_PROVIDER).";
        }
        if (!PROVIDERS.contains(provider)) {
            return "MAIL_PROVIDER is \"" + provider + "\", but it must be one of " + String.join(", ", PROVIDERS) + ".";
        }
        if ("log".equals(provider)) {
            return null;
        }
        if ("brevo".equals(provider) && settings.brevoKey().isEmpty()) {
            return "MAIL_PROVIDER is brevo, but BREVO_API_KEY is not set.";
        }
        if ("resend".equals(provider) && settings.resendKey().isEmpty()) {
            return "MAIL_PROVIDER is resend, but RESEND_API_KEY is not set.";
        }
        if ("smtp".equals(provider) && settings.smtpHost().isEmpty()) {
            return "MAIL_PROVIDER is smtp, but MAIL_HOST is not set.";
        }
        if (!"smtp".equals(provider) && !settings.from().contains("@")) {
            return "MAIL_FROM must be the sender address you verified with the provider.";
        }
        return null;
    }
}
