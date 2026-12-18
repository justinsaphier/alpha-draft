package com.alphadraft.skeleton.research;

import com.alphadraft.skeleton.price.live.FinnhubSymbols;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// Finnhub's GET /company-news?symbol=AAPL&from=2026-12-11&to=2026-12-18, an array of
// { headline, source, url, datetime (unix seconds), summary, image, ... }. Summaries and images are
// dropped: the app shows a headline and a link, not someone else's article. The key travels in a
// header, as for quotes, so it never appears in a URL or a log line.
public class FinnhubHeadlineSource implements HeadlineSource {

    private static final Duration TIMEOUT = Duration.ofSeconds(8);
    private static final int MAX_TITLE = 240;
    private static final int MAX_URL = 1000;

    private final HttpClient http;
    private final String baseUrl;
    private final String apiKey;
    private final FinnhubSymbols symbols;

    public FinnhubHeadlineSource(HttpClient http, String baseUrl, String apiKey, FinnhubSymbols symbols) {
        this.http = http;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
        this.symbols = symbols;
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public CompletableFuture<List<Headline>> fetch(String ticker, LocalDate from, LocalDate to) {
        String symbol = URLEncoder.encode(symbols.toFinnhub(ticker), StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create(baseUrl + "/company-news?symbol=" + symbol + "&from=" + from + "&to=" + to))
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
                throw new IllegalStateException("The news source answered " + response.statusCode());
            }
            return parse(response.body());
        });
    }

    // Skips stories without a title or a web link, and repeats of the same headline.
    static List<Headline> parse(String body) {
        JsonNode root = JsonMapper.shared().readTree(body);
        if (!root.isArray()) {
            throw new IllegalStateException("The news source did not answer with a list");
        }
        List<Headline> all = new ArrayList<>();
        for (JsonNode story : root) {
            String title = text(story, "headline");
            String url = text(story, "url");
            long at = story.path("datetime").asLong(0);
            if (title.isEmpty() || at <= 0 || !isWebLink(url)) {
                continue;
            }
            if (title.length() > MAX_TITLE) {
                title = title.substring(0, MAX_TITLE - 1).trim() + "…";
            }
            all.add(new Headline(title, text(story, "source"), url, Instant.ofEpochSecond(at)));
        }
        all.sort(Comparator.comparing(Headline::at).reversed());
        Set<String> seen = new HashSet<>();
        return all.stream().filter(story -> seen.add(story.title().toLowerCase(Locale.ROOT))).toList();
    }

    // Only http(s) links are ever shown, so a javascript: address can never reach the page.
    private static boolean isWebLink(String url) {
        return url.length() <= MAX_URL && (url.startsWith("https://") || url.startsWith("http://"));
    }

    private static String text(JsonNode story, String field) {
        JsonNode value = story.get(field);
        return value == null || !value.isString() ? "" : value.stringValue().trim();
    }
}
