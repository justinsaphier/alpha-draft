package com.alphadraft.skeleton.research;

import com.alphadraft.skeleton.model.Stock;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

// Who a company is: the blurb from the bundled dataset, or the one an admin wrote instead.
@Service
public class StockProfileService {

    static final String WIKIPEDIA = "wikipedia";
    static final String LEAGUE_OFFICE = "admin";

    // blurbSource is "wikipedia" (link to blurbSourceUrl and name blurbLicense, as CC BY-SA asks),
    // "admin" (written here, nothing to credit) or null when there is no blurb. Any field may be null.
    public record Profile(String tagline, String blurb, String blurbSource, String blurbSourceUrl, String blurbLicense,
                          String industry, String headquarters, Integer founded) {
    }

    private static final BlurbDataset.Entry UNKNOWN = new BlurbDataset.Entry(null, null, null, null, null, null);

    private final BlurbDataset dataset;
    private final BlurbOverrideRepository overrides;
    private final StockFinder stocks;
    private final Clock clock;

    public StockProfileService(BlurbDataset dataset, BlurbOverrideRepository overrides, StockFinder stocks, Clock clock) {
        this.dataset = dataset;
        this.overrides = overrides;
        this.stocks = stocks;
        this.clock = clock;
    }

    public Profile profile(Stock stock) {
        BlurbDataset.Entry entry = dataset.find(stock.getTicker()).orElse(UNKNOWN);
        String written = overrides.findById(stock.getTicker()).map(BlurbOverride::getBlurb).orElse(null);
        if (written != null) {
            return new Profile(entry.tagline(), written, LEAGUE_OFFICE, null, null, entry.industry(),
                    entry.headquarters(), entry.founded());
        }
        boolean hasBlurb = entry.blurb() != null && entry.article() != null;
        return new Profile(entry.tagline(), hasBlurb ? entry.blurb() : null, hasBlurb ? WIKIPEDIA : null,
                hasBlurb ? articleUrl(entry.article()) : null, hasBlurb ? "CC BY-SA 4.0" : null, entry.industry(),
                entry.headquarters(), entry.founded());
    }

    public Profile overrideBlurb(String ticker, String blurb, String adminEmail) {
        Stock stock = stocks.byTicker(ticker);
        String text = blurb == null ? "" : blurb.trim().replaceAll("\\s+", " ");
        if (text.isEmpty()) {
            throw new ResearchException(HttpStatus.BAD_REQUEST, "Write a description, or go back to the original.");
        }
        if (text.length() > BlurbOverride.MAX_LENGTH) {
            throw new ResearchException(HttpStatus.BAD_REQUEST,
                    "Keep the description under " + BlurbOverride.MAX_LENGTH + " characters.");
        }
        overrides.save(new BlurbOverride(stock.getTicker(), text, clock.instant(), adminEmail));
        return profile(stock);
    }

    public Profile restoreBlurb(String ticker) {
        Stock stock = stocks.byTicker(ticker);
        overrides.deleteById(stock.getTicker());
        return profile(stock);
    }

    private static String articleUrl(String title) {
        return "https://en.wikipedia.org/wiki/"
                + URLEncoder.encode(title.replace(' ', '_'), StandardCharsets.UTF_8);
    }
}
