package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

// Which source each setup gets. Made-up prices only ever come from the dev profile.
class LivePriceConfigTest {

    // Finnhub URLs that go nowhere: building the Finnhub source must not connect anyway.
    private static final String[] NOWHERE = {
        "app.live.finnhub.ws-url=ws://127.0.0.1:9",
        "app.live.finnhub.rest-url=http://127.0.0.1:9"
    };

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(LivePriceConfig.class)
            .withBean(Clock.class, Clock::systemUTC)
            .withBean(LiveCloseBook.class, () -> new StoredCloses().close("AAPL", "2026-12-16", "230.5000").book())
            .withPropertyValues(NOWHERE);

    private static ApplicationContextInitializer<ConfigurableApplicationContext> profile(String name) {
        return context -> context.getEnvironment().setActiveProfiles(name);
    }

    @Test
    void theDevProfileSimulatesPricesEvenWithAKey() {
        runner.withInitializer(profile("dev")).withPropertyValues("finnhub.api-key=test-key")
                .run(context -> assertInstanceOf(SimulatedLiveQuoteSource.class, context.getBean(LiveQuoteSource.class)));
    }

    @Test
    void withoutAKeyThereIsNoFeed() {
        runner.run(context -> assertInstanceOf(NoLiveQuoteSource.class, context.getBean(LiveQuoteSource.class)));
        runner.withPropertyValues("finnhub.api-key=   ")
                .run(context -> assertInstanceOf(NoLiveQuoteSource.class, context.getBean(LiveQuoteSource.class)));
        runner.withInitializer(profile("prod"))
                .run(context -> assertInstanceOf(NoLiveQuoteSource.class, context.getBean(LiveQuoteSource.class)));
    }

    @Test
    void aKeyOutsideTheDevProfileUsesFinnhubWithoutConnectingUntilStarted() {
        runner.withPropertyValues("finnhub.api-key=test-key").run(context -> {
            LiveQuoteSource source = context.getBean(LiveQuoteSource.class);
            assertInstanceOf(FinnhubLiveQuoteSource.class, source);
            assertEquals("finnhub", source.name());
            assertFalse(source.isConnected());
            assertEquals(50, source.maxSymbols());
        });
    }

    @Test
    void liveEnabledFalseTurnsTheFeedOffEverywhere() {
        runner.withPropertyValues("finnhub.api-key=test-key", "app.live.enabled=false")
                .run(context -> assertInstanceOf(NoLiveQuoteSource.class, context.getBean(LiveQuoteSource.class)));
        runner.withInitializer(profile("dev")).withPropertyValues("app.live.enabled=false")
                .run(context -> assertInstanceOf(NoLiveQuoteSource.class, context.getBean(LiveQuoteSource.class)));
    }

    @Test
    void aSeedCanBeANumberOrAnyWord() {
        assertEquals(42L, LivePriceConfig.seed("42"));
        assertEquals(7L, LivePriceConfig.seed(" 7 "));
        assertEquals("demo".hashCode(), LivePriceConfig.seed("demo"));
    }
}
