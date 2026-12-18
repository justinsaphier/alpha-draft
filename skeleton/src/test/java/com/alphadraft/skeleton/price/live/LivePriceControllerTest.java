package com.alphadraft.skeleton.price.live;

import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.handler;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.alphadraft.skeleton.auth.TokenService;
import com.alphadraft.skeleton.model.DailyPrice;
import com.alphadraft.skeleton.model.Role;
import com.alphadraft.skeleton.model.Stock;
import com.alphadraft.skeleton.model.User;
import com.alphadraft.skeleton.repository.UserRepository;
import com.alphadraft.skeleton.repository.DailyPriceRepository;
import com.alphadraft.skeleton.repository.StockJpaRepository;
import jakarta.servlet.ServletException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// The live price endpoints through the real app: security, controller, registry and the default
// (no Finnhub key) source, on an H2 database.
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:live-price-controller-test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "app.jwt.secret=test-secret-that-is-at-least-thirty-two-bytes-long",
    "app.jwt.expiration-minutes=60",
    "app.live.max-streams-per-user=2",
    // Live prices are off in tests (src/test/resources/config). On, but with the key blanked here
    // (these properties outrank skeleton/.env and the environment), the app must fall back to none.
    "app.live.enabled=true",
    "finnhub.api-key="
})
@AutoConfigureMockMvc
class LivePriceControllerTest {

    private static final String EVENT_STREAM = "text/event-stream";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenService tokens;

    @Autowired
    private StockJpaRepository stocks;

    @Autowired
    private DailyPriceRepository dailyPrices;

    @Autowired
    private LiveCloseBook closes;

    @Autowired
    private LiveStreamRegistry streams;

    @Autowired
    private LiveQuoteSource source;

    @BeforeEach
    void storedCloses() {
        int apple = stocks.findAll().stream().filter(s -> s.getTicker().equals("AAPL"))
                .mapToInt(Stock::getId).findFirst().orElseThrow();
        close(apple, "2026-12-15", "228.0000");
        close(apple, "2026-12-16", "230.5000");
        closes.reload();
    }

    private void close(int stockId, String day, String price) {
        if (!dailyPrices.exists(stockId, LocalDate.parse(day))) {
            dailyPrices.save(new DailyPrice(stockId, LocalDate.parse(day), new BigDecimal(price), "twelvedata"));
        }
    }

    @Autowired
    private UserRepository users;

    // A token for a saved account: the sign-in filter refuses tokens whose account is gone.
    private String token(String email) {
        User user = users.findByEmail(email).orElseGet(() -> users.save(new User(email, "hash", Role.PLAYER)));
        return tokens.issue(user);
    }

    private MockHttpServletRequestBuilder as(String email, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token(email));
    }

    private MvcResult openStream(String email, String query) throws Exception {
        return mockMvc.perform(as(email, get("/prices/live/stream?" + query).header(HttpHeaders.ACCEPT, EVENT_STREAM)))
                .andExpect(request().asyncStarted())
                .andReturn();
    }

    // What the servlet container does when the browser goes away.
    private static void clientLeaves(MvcResult stream) {
        ((MockAsyncContext) stream.getRequest().getAsyncContext()).complete();
    }

    @Test
    void withoutAFinnhubKeyTheAppUsesNoFeedAndNeverTheSimulatedOne() {
        assertTrue(source instanceof NoLiveQuoteSource);
        assertFalse(source instanceof SimulatedLiveQuoteSource);
        assertEquals("none", source.name());
    }

    @Test
    void bothEndpointsNeedASignInInTheAuthorizationHeader() throws Exception {
        String token = token("ann@example.com");
        int before = streams.openStreams();

        mockMvc.perform(get("/prices/live?symbols=AAPL")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/prices/live?symbols=AAPL&token=" + token)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/prices/live?symbols=AAPL&access_token=" + token)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/prices/live/stream?symbols=AAPL").header(HttpHeaders.ACCEPT, EVENT_STREAM))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/prices/live/stream?symbols=AAPL&token=" + token).header(HttpHeaders.ACCEPT, EVENT_STREAM))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/prices/live?symbols=AAPL").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());

        assertEquals(before, streams.openStreams());
    }

    @Test
    void theSnapshotFallsBackToTheStoredCloseMarkedNotLive() throws Exception {
        mockMvc.perform(as("ann@example.com", get("/prices/live?symbols=aapl,ZZZZ,AAPL")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asOf").isString())
                .andExpect(jsonPath("$.session").value(matchesPattern("PRE|REGULAR|POST|CLOSED")))
                .andExpect(jsonPath("$.source").value("none"))
                .andExpect(jsonPath("$.connected").value(false))
                .andExpect(jsonPath("$.quotes.length()").value(1))
                .andExpect(jsonPath("$.quotes[0].ticker").value("AAPL"))
                .andExpect(jsonPath("$.quotes[0].price").value(230.5))
                .andExpect(jsonPath("$.quotes[0].prevClose").value(228.0))
                .andExpect(jsonPath("$.quotes[0].change").value(2.5))
                .andExpect(jsonPath("$.quotes[0].changePct").value(1.0965))
                .andExpect(jsonPath("$.quotes[0].at").value("2026-12-16T21:00:00Z"))
                .andExpect(jsonPath("$.quotes[0].live").value(false))
                .andExpect(jsonPath("$.unknown.length()").value(1))
                .andExpect(jsonPath("$.unknown[0]").value("ZZZZ"));
    }

    @Test
    void aPoolStockWithNoStoredCloseYetIsKnownButHasNoQuote() throws Exception {
        mockMvc.perform(as("ann@example.com", get("/prices/live?symbols=MSFT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quotes.length()").value(0))
                .andExpect(jsonPath("$.unknown.length()").value(0));
    }

    @Test
    void badRequestsSayWhatIsWrong() throws Exception {
        String sixtyOne = IntStream.rangeClosed(0, 60).mapToObj(i -> "T" + i).collect(Collectors.joining(","));

        mockMvc.perform(as("ann@example.com", get("/prices/live")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Name at least one ticker, e.g. ?symbols=AAPL,MSFT."));
        mockMvc.perform(as("ann@example.com", get("/prices/live?symbols= , ,")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(as("ann@example.com", get("/prices/live").param("symbols", "AAPL,$$$")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("\"$$$\" is not a ticker."));
        mockMvc.perform(as("ann@example.com", get("/prices/live?symbols=" + sixtyOne)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ask for at most 60 tickers at a time."));

        int before = streams.openStreams();
        mockMvc.perform(as("ann@example.com", get("/prices/live/stream").header(HttpHeaders.ACCEPT, EVENT_STREAM)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/json"));
        assertEquals(before, streams.openStreams());
    }

    @Test
    void theStreamStartsWithASnapshotIsNotCachedOrBufferedAndIsForgottenWhenTheClientLeaves() throws Exception {
        int before = streams.openStreams();

        MvcResult stream = openStream("bob@example.com", "symbols=AAPL,MSFT,ZZZZ");

        assertEquals(before + 1, streams.openStreams());
        String body = stream.getResponse().getContentAsString();
        assertTrue(body.startsWith("event:snapshot\ndata:{"), body);
        assertTrue(body.contains("\"ticker\":\"AAPL\""), body);
        assertTrue(body.contains("\"unknown\":[\"ZZZZ\"]"), body);
        assertTrue(body.endsWith("\n\n"), body);
        assertTrue(stream.getResponse().getContentType().startsWith(EVENT_STREAM));
        assertEquals("no-cache", stream.getResponse().getHeader(HttpHeaders.CACHE_CONTROL));
        assertEquals("no", stream.getResponse().getHeader("X-Accel-Buffering"));

        clientLeaves(stream);

        assertEquals(before, streams.openStreams());
    }

    // The JWT filter runs once per request, so it does not run again on the async dispatch that
    // finishes a stream. The controller saves the sign-in so that dispatch is not refused.
    @Test
    void aStreamThatTheServerEndsFinishesSignedIn() throws Exception {
        MvcResult first = openStream("cat@example.com", "symbols=AAPL&client=tab-1");

        // The same tab reconnecting replaces (and so ends) its first stream.
        MvcResult second = openStream("cat@example.com", "symbols=AAPL&client=tab-1");

        mockMvc.perform(asyncDispatch(first))
                .andExpect(status().isOk())
                .andExpect(handler().methodName("stream"));
        clientLeaves(second);
    }

    // Guards the test above: it would catch a missing sign-in, because Spring Security refuses
    // the async dispatch of a stream that has no saved sign-in.
    @Test
    void withoutTheSavedSignInTheEndOfAStreamWouldBeRefused() throws Exception {
        MvcResult first = openStream("dan@example.com", "symbols=AAPL&client=tab-1");
        MvcResult second = openStream("dan@example.com", "symbols=AAPL&client=tab-1");
        first.getRequest().removeAttribute(RequestAttributeSecurityContextRepository.DEFAULT_REQUEST_ATTR_NAME);

        assertThrows(ServletException.class, () -> mockMvc.perform(asyncDispatch(first)));
        clientLeaves(second);
    }

    @Test
    void eachUserMayOnlyHaveAFewStreamsOpen() throws Exception {
        MvcResult one = openStream("eve@example.com", "symbols=AAPL");
        MvcResult two = openStream("eve@example.com", "symbols=AAPL");

        mockMvc.perform(as("eve@example.com", get("/prices/live/stream?symbols=AAPL").header(HttpHeaders.ACCEPT, EVENT_STREAM)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "5"))
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.message").value(startsWith("You already have 2 live price streams open.")));
        // Another user is not affected.
        MvcResult other = openStream("fay@example.com", "symbols=AAPL");

        clientLeaves(one);
        MvcResult three = openStream("eve@example.com", "symbols=AAPL");
        clientLeaves(two);
        clientLeaves(three);
        clientLeaves(other);
    }
}
