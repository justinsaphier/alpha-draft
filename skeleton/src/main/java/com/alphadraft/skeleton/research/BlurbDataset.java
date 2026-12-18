package com.alphadraft.skeleton.research;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// What each company does, from stock-blurbs.json: text fetched from Wikipedia once, by
// scripts/build_stock_blurbs.py, and shipped with the app. Nothing here goes online. A missing or
// broken file only costs the blurbs, never the stock pages.
@Component
public class BlurbDataset {

    // article is the Wikipedia title the blurb comes from. Any field may be null.
    public record Entry(String article, String tagline, String blurb, String industry, String headquarters,
                        Integer founded) {
    }

    private static final Logger log = LoggerFactory.getLogger(BlurbDataset.class);

    private final Map<String, Entry> byTicker;

    public BlurbDataset() {
        this("stock-blurbs.json");
    }

    BlurbDataset(String resource) {
        Map<String, Entry> loaded = new HashMap<>();
        try (InputStream in = new ClassPathResource(resource).getInputStream()) {
            JsonNode stocks = JsonMapper.shared().readTree(in).path("stocks");
            stocks.properties().forEach(field -> {
                JsonNode entry = field.getValue();
                loaded.put(field.getKey(), new Entry(text(entry, "article"), text(entry, "tagline"), text(entry, "blurb"),
                        text(entry, "industry"), text(entry, "headquarters"),
                        entry.path("founded").isInt() ? entry.path("founded").intValue() : null));
            });
        } catch (IOException | JacksonException e) {
            log.warn("Company blurbs are unavailable: {}", e.getMessage());
        }
        byTicker = Map.copyOf(loaded);
    }

    public Optional<Entry> find(String ticker) {
        return Optional.ofNullable(byTicker.get(ticker));
    }

    public int size() {
        return byTicker.size();
    }

    private static String text(JsonNode entry, String field) {
        JsonNode value = entry.get(field);
        return value == null || !value.isString() ? null : value.stringValue();
    }
}
