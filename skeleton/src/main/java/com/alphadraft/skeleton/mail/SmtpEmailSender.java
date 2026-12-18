package com.alphadraft.skeleton.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

// Sends through the SMTP server in the MAIL_* settings. Fine on a laptop or a paid host; Render's free
// plan blocks the SMTP ports, so production uses an HTTPS API sender instead.
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mail;
    private final String from;
    private final String fromName;

    public SmtpEmailSender(JavaMailSender mail, String from, String fromName) {
        this.mail = mail;
        this.from = from;
        this.fromName = fromName;
    }

    @Override
    public void send(EmailMessage message) {
        try {
            MimeMessage mime = mail.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, StandardCharsets.UTF_8.name());
            helper.setFrom(from, fromName);
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            helper.setText(message.text(), message.html());
            for (Map.Entry<String, String> header : message.headers().entrySet()) {
                mime.setHeader(header.getKey(), header.getValue());
            }
            mail.send(mime);
        } catch (MailAuthenticationException | MailParseException e) {
            throw new EmailSendException("The mail server refused it: " + e.getMessage(), false);
        } catch (MailException e) {
            throw new EmailSendException("The mail server could not be used: " + e.getMessage(), true);
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new EmailSendException("The email could not be built: " + e.getMessage(), false);
        }
    }

    @Override
    public String name() {
        return "SMTP";
    }
}
