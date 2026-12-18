package com.alphadraft.skeleton.research;

import com.alphadraft.skeleton.price.live.FinnhubSymbols;
import java.net.http.HttpClient;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

// Chooses the news source: Finnhub when FINNHUB_API_KEY is set, otherwise none. The dev profile never
// has one, whatever the environment says. app.news.enabled=false turns headlines off everywhere.
@Configuration
public class ResearchConfig {

    private static final Logger log = LoggerFactory.getLogger(ResearchConfig.class);

    @Bean
    @Profile("dev")
    public HeadlineSource noHeadlineSource() {
        return HeadlineSource.NONE;
    }

    @Bean
    @Profile("!dev")
    public HeadlineSource headlineSource(@Value("${finnhub.api-key:}") String apiKey,
                                         @Value("${app.news.enabled:true}") boolean enabled,
                                         @Value("${app.live.finnhub.rest-url:https://finnhub.io/api/v1}") String restUrl,
                                         @Value("${app.live.finnhub.class-separator:.}") String classSeparator) {
        String key = apiKey == null ? "" : apiKey.trim();
        if (!enabled || key.isEmpty()) {
            log.info("Stock headlines are off ({})", enabled ? "FINNHUB_API_KEY is not set" : "app.news.enabled=false");
            return HeadlineSource.NONE;
        }
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        return new FinnhubHeadlineSource(http, restUrl, key, new FinnhubSymbols(classSeparator));
    }
}
