package com.alphadraft.skeleton.price.live;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

// One message from Finnhub's WebSocket, as read by FinnhubMessageParser. Documented shapes:
//   {"type":"trade","data":[{"s":"AAPL","p":234.12,"t":1700000000000,"v":100}, ...]}
//   {"type":"ping"}
//   {"type":"error","msg":"..."}
public sealed interface FinnhubMessage {

    // One trade: Finnhub's symbol, the price and the trade time (t is milliseconds since the epoch).
    record Trade(String symbol, BigDecimal price, Instant at) {
    }

    // Trades that passed the checks. Entries with a missing symbol, price or time are dropped.
    record Trades(List<Trade> trades) implements FinnhubMessage {
    }

    // A keep-alive. Finnhub does not ask for an answer; it only shows the connection is alive.
    record Ping() implements FinnhubMessage {
    }

    record Error(String message) implements FinnhubMessage {

        // Finnhub's wording for going over the plan's symbol limit is not documented, so any error
        // that talks about symbols and a limit counts. Unverified against the live API.
        public boolean isSymbolLimit() {
            String text = message == null ? "" : message.toLowerCase(Locale.ROOT);
            return text.contains("symbol") && (text.contains("limit") || text.contains("too many") || text.contains("max"));
        }
    }

    // Valid JSON of a type this client does not use (e.g. news).
    record Ignored(String type) implements FinnhubMessage {
    }

    // Not JSON, or not the documented shape. Dropped; the reason is for the debug log.
    record Malformed(String reason) implements FinnhubMessage {
    }
}
