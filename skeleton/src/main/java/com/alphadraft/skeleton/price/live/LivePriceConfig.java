package com.alphadraft.skeleton.price.live;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

// Chooses where live prices come from:
//   dev profile                          SimulatedLiveQuoteSource (made-up ticks, any hour)
//   any other profile, FINNHUB_API_KEY   FinnhubLiveQuoteSource
//   any other profile, no key            NoLiveQuoteSource (pages show the last close)
// app.live.enabled=false turns the feed off everywhere. The simulated source exists only under
// @Profile("dev"), so production can never show made-up prices.
@Configuration
public class LivePriceConfig {

    private static final Logger log = LoggerFactory.getLogger(LivePriceConfig.class);

    // Two threads: the push loop never waits behind a slow database reload.
    @Bean(destroyMethod = "close")
    public ExecutorLiveScheduler liveScheduler() {
        return new ExecutorLiveScheduler("live-prices", 2);
    }

    @Bean
    @Profile("dev")
    public LiveQuoteSource simulatedLiveQuoteSource(LiveCloseBook closes, Clock clock,
                                                    @Value("${app.live.enabled:true}") boolean enabled,
                                                    @Value("${app.live.max-symbols:50}") int maxSymbols,
                                                    @Value("${app.live.simulated.seed:}") String seed) {
        if (!enabled) {
            return new NoLiveQuoteSource();
        }
        log.warn("Dev profile: live prices are SIMULATED, not real market data");
        return SimulatedLiveQuoteSource.create(closes::latestClose, clock, seed(seed), maxSymbols);
    }

    @Bean
    @Profile("!dev")
    public LiveQuoteSource liveQuoteSource(Clock clock,
                                           @Value("${finnhub.api-key:}") String apiKey,
                                           @Value("${app.live.enabled:true}") boolean enabled,
                                           @Value("${app.live.max-symbols:50}") int maxSymbols,
                                           @Value("${app.live.rest-calls-per-minute:50}") int restCallsPerMinute,
                                           @Value("${app.live.finnhub.ws-url:" + FinnhubLiveQuoteSource.DEFAULT_WS_URL + "}") String wsUrl,
                                           @Value("${app.live.finnhub.rest-url:" + FinnhubLiveQuoteSource.DEFAULT_REST_URL + "}") String restUrl,
                                           @Value("${app.live.finnhub.class-separator:.}") String classSeparator) {
        String key = apiKey == null ? "" : apiKey.trim();
        if (!enabled || key.isEmpty()) {
            log.info("Live prices are off ({}); pages show the last stored close",
                    enabled ? "FINNHUB_API_KEY is not set" : "app.live.enabled=false");
            return new NoLiveQuoteSource();
        }
        return FinnhubLiveQuoteSource.create(key, wsUrl, restUrl, classSeparator, maxSymbols, restCallsPerMinute, clock);
    }

    // A fixed seed repeats the same made-up prices run after run; no seed picks a new one each start.
    static long seed(String configured) {
        if (configured == null || configured.isBlank()) {
            return System.nanoTime();
        }
        try {
            return Long.parseLong(configured.trim());
        } catch (NumberFormatException e) {
            return configured.trim().hashCode();
        }
    }
}
