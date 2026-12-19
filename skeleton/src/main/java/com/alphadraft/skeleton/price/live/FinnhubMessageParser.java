package com.alphadraft.skeleton.price.live;

import com.alphadraft.skeleton.price.live.FinnhubMessage.Malformed;
import com.alphadraft.skeleton.price.live.FinnhubMessage.Trade;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// Reads Finnhub WebSocket messages and REST quotes, and writes subscribe requests. Never throws on
// input: anything unexpected becomes a Malformed message (or no quote), so one bad message cannot
// break the connection. Prices are read as exact decimals, not doubles.
public final class FinnhubMessageParser {

    // A REST /quote answer: c is the current price, t its time in seconds since the epoch.
    public record RestQuote(BigDecimal price, Instant at) {
    }

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();

    public FinnhubMessage parse(String text) {
        JsonNode root = read(text);
        if (root == null || !root.isObject()) {
            return new Malformed("not a JSON object");
        }
        String type = string(root.get("type"));
        if (type == null) {
            return new Malformed("no type");
        }
        switch (type) {
            case "trade":
                return trades(root.get("data"));
            case "ping":
                return new FinnhubMessage.Ping();
            case "error":
                String message = string(root.get("msg"));
                return new FinnhubMessage.Error(message == null ? "" : message);
            default:
                return new FinnhubMessage.Ignored(type);
        }
    }

    // Finnhub answers an unknown symbol with zeros ({"c":0,...,"t":0}), which counts as no quote.
    public Optional<RestQuote> parseQuote(String text) {
        JsonNode root = read(text);
        if (root == null || !root.isObject()) {
            return Optional.empty();
        }
        JsonNode price = root.get("c");
        JsonNode time = root.get("t");
        if (price == null || time == null || !price.isNumber() || !time.isNumber()) {
            return Optional.empty();
        }
        try {
            BigDecimal value = price.decimalValue();
            long seconds = time.longValue();
            if (value.signum() <= 0 || seconds <= 0) {
                return Optional.empty();
            }
            return Optional.of(new RestQuote(value, Instant.ofEpochSecond(seconds)));
        } catch (RuntimeException e) {
            // A time that is not a whole number, or out of range.
            return Optional.empty();
        }
    }

    // {"type":"subscribe","symbol":"AAPL"} or the same with "unsubscribe".
    public static String subscription(boolean subscribe, String symbol) {
        return JSON.writeValueAsString(JSON.createObjectNode()
                .put("type", subscribe ? "subscribe" : "unsubscribe")
                .put("symbol", symbol));
    }

    private static FinnhubMessage trades(JsonNode data) {
        if (data == null || !data.isArray()) {
            return new Malformed("trade message without a data array");
        }
        List<Trade> trades = new ArrayList<>();
        for (JsonNode item : data.values()) {
            if (!item.isObject()) {
                continue;
            }
            String symbol = string(item.get("s"));
            JsonNode price = item.get("p");
            JsonNode time = item.get("t");
            if (symbol == null || symbol.isBlank() || price == null || !price.isNumber()
                    || time == null || !time.isNumber()) {
                continue;
            }
            try {
                BigDecimal value = price.decimalValue();
                long millis = time.longValue();
                if (value.signum() > 0 && millis > 0) {
                    trades.add(new Trade(symbol, value, Instant.ofEpochMilli(millis)));
                }
            } catch (RuntimeException e) {
                // A time that is not a whole number, or out of range: drop this entry only.
            }
        }
        return new FinnhubMessage.Trades(List.copyOf(trades));
    }

    private static JsonNode read(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return JSON.readTree(text);
        } catch (JacksonException | IllegalArgumentException e) {
            return null;
        }
    }

    private static String string(JsonNode node) {
        return node != null && node.isString() ? node.stringValue() : null;
    }
}
