package com.alphadraft.skeleton.price.live;

import com.alphadraft.skeleton.price.live.FinnhubMessageParser.RestQuote;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

// Finnhub's REST quote, GET {base}/quote?symbol=AAPL -> {"c": current, "pc": previous close,
// "t": unix seconds, ...}, for watched tickers that did not fit in the WebSocket. The key goes in
// the X-Finnhub-Token header (Finnhub accepts it there as well as in a token= parameter), so it
// never appears in a URL or a log line.
public class FinnhubQuoteClient {

    // Finnhub answered 429: the caller should pause its calls for a while.
    public static class RateLimitedException extends RuntimeException {
        RateLimitedException() {
            super("Finnhub rate limit reached");
        }
    }

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final HttpClient http;
    private final String baseUrl;
    private final String apiKey;
    private final FinnhubMessageParser parser = new FinnhubMessageParser();

    public FinnhubQuoteClient(HttpClient http, String baseUrl, String apiKey) {
        this.http = http;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
    }

    // Empty for an unknown symbol or any answer other than 200. Fails with RateLimitedException on 429.
    public CompletableFuture<Optional<RestQuote>> quote(String symbol) {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create(baseUrl + "/quote?symbol=" + URLEncoder.encode(symbol, StandardCharsets.UTF_8)))
                .timeout(TIMEOUT)
                .header("X-Finnhub-Token", apiKey)
                .header("Accept", "application/json")
                .GET()
                .build();
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenApply(response -> {
            if (response.statusCode() == 429) {
                throw new RateLimitedException();
            }
            if (response.statusCode() != 200) {
                return Optional.empty();
            }
            return parser.parseQuote(response.body());
        });
    }
}
