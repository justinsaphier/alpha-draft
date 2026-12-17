package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// The REST quote client against a local HTTP server standing in for Finnhub.
class FinnhubQuoteClientTest {

    private HttpServer server;
    private final List<String> queries = new ArrayList<>();
    private final List<String> tokens = new ArrayList<>();
    private volatile int status = 200;
    private volatile String body = "{}";

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/api/v1/quote", exchange -> {
            queries.add(exchange.getRequestURI().getRawQuery());
            tokens.add(exchange.getRequestHeaders().getFirst("X-Finnhub-Token"));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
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

    private FinnhubQuoteClient client() {
        return new FinnhubQuoteClient(HttpClient.newHttpClient(),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/api/v1/", "test-key");
    }

    @Test
    void readsTheQuoteAndSendsTheKeyInAHeaderNotTheUrl() throws Exception {
        body = "{\"c\":512.25,\"d\":1.5,\"dp\":0.29,\"h\":515,\"l\":508,\"o\":510,\"pc\":510.75,\"t\":1765990800}";

        FinnhubMessageParser.RestQuote quote = client().quote("BRK.B").get(5, TimeUnit.SECONDS).orElseThrow();

        assertEquals(new BigDecimal("512.25"), quote.price());
        assertEquals(Instant.ofEpochSecond(1765990800L), quote.at());
        assertEquals(List.of("symbol=BRK.B"), queries);
        assertEquals(List.of("test-key"), tokens);
        assertFalse(queries.get(0).contains("test-key"));
    }

    @Test
    void anUnknownSymbolOrAnErrorStatusHasNoQuote() throws Exception {
        body = "{\"c\":0,\"d\":null,\"dp\":null,\"h\":0,\"l\":0,\"o\":0,\"pc\":0,\"t\":0}";
        assertTrue(client().quote("ZZZZ").get(5, TimeUnit.SECONDS).isEmpty());

        status = 403;
        body = "{\"error\":\"You don't have access to this resource.\"}";
        assertTrue(client().quote("AAPL").get(5, TimeUnit.SECONDS).isEmpty());
    }

    @Test
    void tooManyRequestsFailsSoTheCallerCanPause() {
        status = 429;
        body = "{\"error\":\"API limit reached.\"}";

        ExecutionException e = assertThrows(ExecutionException.class,
                () -> client().quote("AAPL").get(5, TimeUnit.SECONDS));
        assertInstanceOf(FinnhubQuoteClient.RateLimitedException.class, e.getCause());
    }
}
