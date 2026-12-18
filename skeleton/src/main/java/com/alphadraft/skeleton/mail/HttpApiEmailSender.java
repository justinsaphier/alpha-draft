package com.alphadraft.skeleton.mail;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// Sends through an email provider's HTTPS API (one JSON POST per message). Port 443 is open on every
// host, unlike SMTP's ports, which Render's free plan blocks. Subclasses say what the provider's URL,
// key header and JSON look like.
abstract class HttpApiEmailSender implements EmailSender {

    static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_REASON = 300;

    private final RestClient http;
    private final String apiKey;

    HttpApiEmailSender(String url, String apiKey, Duration timeout) {
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        requests.setReadTimeout(timeout);
        this.http = RestClient.builder().requestFactory(requests).baseUrl(url).build();
        this.apiKey = apiKey;
    }

    // Adds the provider's authentication header.
    abstract void authenticate(HttpHeaders headers, String apiKey);

    abstract Map<String, Object> body(EmailMessage message);

    @Override
    public void send(EmailMessage message) {
        try {
            http.post()
                    .headers(headers -> authenticate(headers, apiKey))
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body(message))
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (request, response) -> {
                        int status = response.getStatusCode().value();
                        String reason = new String(response.getBody().readNBytes(MAX_REASON)).replaceAll("\\s+", " ");
                        // Too many requests and provider outages pass; a refused key or sender does not.
                        throw new EmailSendException(name() + " answered " + status + ": " + withoutKey(reason),
                                status == 408 || status == 429 || status >= 500);
                    })
                    .toBodilessEntity();
        } catch (ResourceAccessException e) {
            throw new EmailSendException(name() + " could not be reached: " + withoutKey(String.valueOf(e.getMessage())), true);
        } catch (RestClientException e) {
            throw new EmailSendException(name() + " gave an unreadable answer: " + withoutKey(String.valueOf(e.getMessage())), false);
        }
    }

    // The provider's own words help the owner fix a setup problem, but the key must never reach the log.
    private String withoutKey(String text) {
        return apiKey.isEmpty() ? text : text.replace(apiKey, "***");
    }
}
