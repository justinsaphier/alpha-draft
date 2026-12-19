package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

// The test suite can never reach the real Finnhub, even when skeleton/.env or the environment
// holds a real FINNHUB_API_KEY: src/test/resources/config/application.properties turns live prices
// off for every test and points the Finnhub URLs at a closed local port.
// FINNHUB_API_KEY=dummy below stands in for the key that skeleton/.env would provide.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:live-feed-off-in-tests-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "FINNHUB_API_KEY=dummy"
})
class LiveFeedOffInTestsTest {

    @Autowired
    private Environment environment;

    @Autowired
    private LiveQuoteSource source;

    @Test
    void aFinnhubKeyFromDotEnvDoesNotTurnOnTheFeedInTests() {
        assertEquals("dummy", environment.getProperty("finnhub.api-key"));
        assertEquals("false", environment.getProperty("app.live.enabled"));

        assertInstanceOf(NoLiveQuoteSource.class, source);
    }

    @Test
    void evenATestThatTurnsTheFeedOnWouldOnlyReachALocalClosedPort() {
        assertEquals("ws://127.0.0.1:9", environment.getProperty("app.live.finnhub.ws-url"));
        assertEquals("http://127.0.0.1:9", environment.getProperty("app.live.finnhub.rest-url"));
    }
}
