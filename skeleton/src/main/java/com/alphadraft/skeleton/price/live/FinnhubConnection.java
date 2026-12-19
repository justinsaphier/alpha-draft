package com.alphadraft.skeleton.price.live;

import java.util.concurrent.CompletableFuture;

// One open connection to Finnhub's WebSocket. FinnhubLiveQuoteSource only talks to this interface,
// so its reconnect and subscription logic can be tested without a network.
public interface FinnhubConnection {

    // Sends a text message. Messages go out in the order they were sent.
    void send(String text);

    // Closes the connection. The handler may or may not hear about it afterwards.
    void close();

    // What the connection reports, from its own threads.
    interface Handler {

        // One whole text message (frames already joined).
        void onText(String message);

        // The connection ended: closed by either side or failed. Called at most once.
        void onClosed(String reason);
    }

    // Opens connections. The future fails if the connection cannot be made; its message never
    // contains the API key.
    interface Connector {

        CompletableFuture<FinnhubConnection> connect(Handler handler);
    }
}
