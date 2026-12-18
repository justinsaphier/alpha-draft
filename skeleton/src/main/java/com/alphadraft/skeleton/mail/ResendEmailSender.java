package com.alphadraft.skeleton.mail;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;

// Resend's email API. It only sends to other people from a domain the owner has verified, so it is the
// upgrade for when the league has its own domain.
public class ResendEmailSender extends HttpApiEmailSender {

    public static final String URL = "https://api.resend.com/emails";

    private final String from;

    public ResendEmailSender(String url, String apiKey, String from, String fromName) {
        this(url, apiKey, from, fromName, TIMEOUT);
    }

    ResendEmailSender(String url, String apiKey, String from, String fromName, Duration timeout) {
        super(url, apiKey, timeout);
        this.from = fromName.replaceAll("[<>\"]", "") + " <" + from + ">";
    }

    @Override
    void authenticate(HttpHeaders headers, String apiKey) {
        headers.setBearerAuth(apiKey);
    }

    @Override
    Map<String, Object> body(EmailMessage message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", from);
        body.put("to", List.of(message.to()));
        body.put("subject", message.subject());
        body.put("html", message.html());
        body.put("text", message.text());
        if (!message.headers().isEmpty()) {
            body.put("headers", message.headers());
        }
        return body;
    }

    @Override
    public String name() {
        return "Resend";
    }
}
