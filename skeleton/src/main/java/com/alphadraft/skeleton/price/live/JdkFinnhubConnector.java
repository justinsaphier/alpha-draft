package com.alphadraft.skeleton.price.live;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

// Connects to Finnhub with Java's built-in WebSocket client (java.net.http), no extra library.
// Finnhub takes the key in the URL (wss://ws.finnhub.io?token=KEY), so the URL is never logged
// and any error text is scrubbed of the key before it leaves this class.
final class JdkFinnhubConnector implements FinnhubConnection.Connector {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    private final HttpClient http;
    private final URI uri;
    private final String apiKey;

    JdkFinnhubConnector(HttpClient http, String wsUrl, String apiKey) {
        this.http = http;
        this.apiKey = apiKey;
        String separator = wsUrl.contains("?") ? "&" : "?";
        this.uri = URI.create(wsUrl + separator + "token=" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8));
    }

    @Override
    public CompletableFuture<FinnhubConnection> connect(FinnhubConnection.Handler handler) {
        return http.newWebSocketBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .buildAsync(uri, new Listener(handler))
                .handle((webSocket, error) -> {
                    if (error != null) {
                        throw new CompletionException(new IOException(describe(error)));
                    }
                    return (FinnhubConnection) new Connection(webSocket);
                });
    }

    private String describe(Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        if (cause instanceof WebSocketHandshakeException handshake) {
            return "handshake refused with HTTP " + handshake.getResponse().statusCode();
        }
        String message = cause.getMessage() == null ? "" : ": " + cause.getMessage();
        return redact(cause.getClass().getSimpleName() + message);
    }

    private String redact(String text) {
        return apiKey.isEmpty() ? text : text.replace(apiKey, "***");
    }

    // Joins frames into whole messages and asks for one message at a time. Ping frames are answered
    // with a pong by the JDK itself.
    private final class Listener implements WebSocket.Listener {

        private final FinnhubConnection.Handler handler;
        private final StringBuilder partial = new StringBuilder();
        private final AtomicBoolean ended = new AtomicBoolean();

        Listener(FinnhubConnection.Handler handler) {
            this.handler = handler;
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                String message = partial.toString();
                partial.setLength(0);
                handler.onText(message);
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            ended("closed by Finnhub (" + statusCode + (reason == null || reason.isBlank() ? "" : " " + reason) + ")");
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            ended("failed: " + describe(error));
        }

        private void ended(String reason) {
            if (ended.compareAndSet(false, true)) {
                handler.onClosed(redact(reason));
            }
        }
    }

    private static final class Connection implements FinnhubConnection {

        private final WebSocket webSocket;
        // The JDK allows one send in flight at a time, so each send waits for the one before.
        private CompletableFuture<?> sending = CompletableFuture.completedFuture(null);

        Connection(WebSocket webSocket) {
            this.webSocket = webSocket;
        }

        @Override
        public synchronized void send(String text) {
            sending = sending.handle((ignored, error) -> null)
                    .thenCompose(ignored -> webSocket.sendText(text, true));
        }

        @Override
        public synchronized void close() {
            sending.handle((ignored, error) -> null)
                    .thenCompose(ignored -> webSocket.sendClose(WebSocket.NORMAL_CLOSURE, ""))
                    .orTimeout(5, TimeUnit.SECONDS)
                    .whenComplete((ignored, error) -> webSocket.abort());
        }
    }
}
