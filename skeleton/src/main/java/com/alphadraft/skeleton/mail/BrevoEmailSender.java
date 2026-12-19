package com.alphadraft.skeleton.mail;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;

// Brevo's transactional email API: free for 300 a day, and the sender can be a verified personal
// address, so no domain is needed.
public class BrevoEmailSender extends HttpApiEmailSender {

    public static final String URL = "https://api.brevo.com/v3/smtp/email";

    private final String from;
    private final String fromName;

    public BrevoEmailSender(String url, String apiKey, String from, String fromName) {
        this(url, apiKey, from, fromName, TIMEOUT);
    }

    BrevoEmailSender(String url, String apiKey, String from, String fromName, Duration timeout) {
        super(url, apiKey, timeout);
        this.from = from;
        this.fromName = fromName;
    }

    @Override
    void authenticate(HttpHeaders headers, String apiKey) {
        headers.set("api-key", apiKey);
    }

    @Override
    Map<String, Object> body(EmailMessage message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sender", Map.of("name", fromName, "email", from));
        body.put("to", List.of(Map.of("email", message.to())));
        body.put("subject", message.subject());
        body.put("htmlContent", message.html());
        body.put("textContent", message.text());
        if (!message.headers().isEmpty()) {
            body.put("headers", message.headers());
        }
        return body;
    }

    @Override
    public String name() {
        return "Brevo";
    }
}
