package com.alphadraft.skeleton.research;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.alphadraft.skeleton.price.live.FinnhubSymbols;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// The news client against a local HTTP server standing in for Finnhub.
class FinnhubHeadlineSourceTest {

    private HttpServer server;
    private final List<String> requests = new ArrayList<>();
    private volatile int status = 200;
    private volatile String body = "[]";

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/api/v1/company-news", exchange -> {
            requests.add(exchange.getRequestURI().getRawQuery() + " " + exchange.getRequestHeaders().getFirst("X-Finnhub-Token"));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private List<Headline> fetch(String ticker) throws Exception {
        return new FinnhubHeadlineSource(HttpClient.newHttpClient(),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/api/v1/", "test-key", new FinnhubSymbols("."))
                .fetch(ticker, LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 18)).get();
    }

    @Test
    void asksForTheWeekWithTheKeyInAHeader() throws Exception {
        fetch("BRK.B");
        assertEquals(List.of("symbol=BRK.B&from=2026-12-11&to=2026-12-18 test-key"), requests);
    }

    @Test
    void keepsHeadlinesWithWebLinksNewestFirstWithoutRepeats() throws Exception {
        body = """
                [{"headline":"Older","source":"Reuters","url":"https://example.com/1","datetime":1700000000,"summary":"x"},
                 {"headline":"Newer","source":"CNBC","url":"https://example.com/2","datetime":1700000500},
                 {"headline":"older","source":"Copycat","url":"https://example.com/3","datetime":1600000000},
                 {"headline":"Bad link","source":"X","url":"javascript:alert(1)","datetime":1700000600},
                 {"headline":"","source":"X","url":"https://example.com/4","datetime":1700000700},
                 {"source":"X"}, 7]""";
        assertEquals(List.of(
                new Headline("Newer", "CNBC", "https://example.com/2", Instant.ofEpochSecond(1700000500)),
                new Headline("Older", "Reuters", "https://example.com/1", Instant.ofEpochSecond(1700000000))), fetch("AAPL"));
    }

    @Test
    void failuresAndRateLimitsAreErrorsNotEmptyNews() {
        status = 429;
        assertInstanceOf(HeadlineSource.RateLimitedException.class,
                assertThrows(ExecutionException.class, () -> fetch("AAPL")).getCause());
        status = 500;
        assertThrows(ExecutionException.class, () -> fetch("AAPL"));
        status = 200;
        body = "{\"error\":\"no access\"}";
        assertThrows(ExecutionException.class, () -> fetch("AAPL"));
    }
}
