package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

// The dev-profile check from docs/live-prices.md, on a real port: what
//   curl -N -H "Authorization: Bearer <token>" "http://localhost:8093/prices/live/stream?symbols=AAPL,MSFT"
// shows. A snapshot first, then a batch of simulated quotes about once a second.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:live-price-dev-stream-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    // Live prices are off in tests (src/test/resources/config); the dev profile only ever
    // simulates, so turning them on here cannot reach Finnhub.
    "app.live.enabled=true",
    "app.live.simulated.seed=42"
})
@ActiveProfiles("dev")
class LivePriceDevStreamTest {

    private record Event(String name, String data, long atMillis) {
    }

    private static final Pattern TICKER = Pattern.compile("\"ticker\":\"([A-Z.]+)\"");

    @LocalServerPort
    private int port;

    @Autowired
    private TokenService tokens;

    @Autowired
    private UserRepository users;

    // The sign-in filter refuses tokens whose account is gone, so the stream's user must exist.
    private User savedUser(String email) {
        return users.findByEmail(email).orElseGet(() -> users.save(new User(email, "hash", Role.PLAYER)));
    }

    @Autowired
    private LiveQuoteSource source;

    @Autowired
    private LiveStreamRegistry streams;

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    void streamsASnapshotThenSimulatedQuotesAboutOnceASecond() throws Exception {
        assertInstanceOf(SimulatedLiveQuoteSource.class, source);
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/prices/live/stream?symbols=AAPL,MSFT"))
                .header("Authorization", "Bearer " + tokens.issue(savedUser("dev@example.com")))
                .header("Accept", "text/event-stream")
                .build();

        HttpResponse<InputStream> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofInputStream());
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("text/event-stream"));
        assertEquals("no-cache", response.headers().firstValue("Cache-Control").orElse(""));
        assertEquals("no", response.headers().firstValue("X-Accel-Buffering").orElse(""));

        List<Event> events = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            String name = null;
            StringBuilder data = new StringBuilder();
            String line;
            while (events.stream().filter(e -> e.name().equals("quotes")).count() < 4 && (line = reader.readLine()) != null) {
                if (line.startsWith("event:")) {
                    name = line.substring("event:".length()).trim();
                } else if (line.startsWith("data:")) {
                    data.append(line.substring("data:".length()));
                } else if (line.isEmpty() && name != null) {
                    events.add(new Event(name, data.toString(), System.currentTimeMillis()));
                    name = null;
                    data.setLength(0);
                }
            }
        }

        assertEquals("snapshot", events.get(0).name());
        assertTrue(events.get(0).data().contains("\"source\":\"simulated\""), events.get(0).data());
        List<Event> quotes = events.stream().filter(e -> e.name().equals("quotes")).toList();
        assertEquals(4, quotes.size());
        for (Event event : quotes) {
            assertTrue(event.data().contains("\"live\":true"), event.data());
            Matcher tickers = TICKER.matcher(event.data());
            while (tickers.find()) {
                assertTrue(List.of("AAPL", "MSFT").contains(tickers.group(1)), event.data());
            }
        }
        // At most one batch a second (allowing for scheduling jitter), and not much slower.
        for (int i = 1; i < quotes.size(); i++) {
            long gap = quotes.get(i).atMillis() - quotes.get(i - 1).atMillis();
            assertTrue(gap >= 700 && gap <= 2500, "gap between batches " + gap + " ms");
        }

        // The client has gone: the server notices on a following send and forgets the stream.
        long deadline = System.currentTimeMillis() + 15_000;
        while (streams.openStreams() > 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertEquals(0, streams.openStreams());
    }
}
