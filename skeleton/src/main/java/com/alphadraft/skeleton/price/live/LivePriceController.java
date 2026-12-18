package com.alphadraft.skeleton.price.live;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

// Live prices for signed-in users (GET /prices/** needs a sign-in; see SecurityConfig).
//   GET /prices/live?symbols=AAPL,MSFT          one snapshot; the 1-second polling fallback
//   GET /prices/live/stream?symbols=AAPL,MSFT   Server-Sent Events: "snapshot", then "quotes" at
//                                               most once a second, "status" on changes, and a
//                                               comment heartbeat every 15 s
// Both take an optional client=<id> naming the browser tab, so a reconnecting tab replaces its old
// stream. The token must come in the Authorization header; tokens in the URL are not accepted.
@RestController
@RequestMapping("/prices/live")
public class LivePriceController {

    static final int MAX_SYMBOLS_PER_REQUEST = 60;

    private static final Pattern TICKER = Pattern.compile("[A-Z][A-Z0-9.\\-]{0,9}");
    private static final Pattern CLIENT_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    // SecurityConfig is stateless, so Spring Security carries a sign-in between dispatches of one
    // request in a request attribute. The JWT filter does not run again on the async dispatch that
    // ends a stream; saving the sign-in here keeps that dispatch signed in instead of failing with 401.
    private static final SecurityContextRepository SIGN_IN_FOR_ASYNC = new RequestAttributeSecurityContextRepository();

    private record Symbols(List<String> known, List<String> unknown) {
    }

    private final LivePriceService prices;
    private final LiveCloseBook closes;
    private final LiveSubscriptionManager subscriptions;
    private final LiveStreamRegistry streams;
    private final long streamTimeoutMs;

    public LivePriceController(LivePriceService prices, LiveCloseBook closes, LiveSubscriptionManager subscriptions,
                               LiveStreamRegistry streams,
                               @Value("${app.live.stream-timeout-ms:900000}") long streamTimeoutMs) {
        this.prices = prices;
        this.closes = closes;
        this.subscriptions = subscriptions;
        this.streams = streams;
        this.streamTimeoutMs = streamTimeoutMs;
    }

    @GetMapping
    public LiveSnapshot snapshot(@RequestParam(name = "symbols", required = false) String symbols,
                                 @RequestParam(name = "client", required = false) String client,
                                 Principal principal) {
        Symbols parsed = parse(symbols);
        String page = clientId(client);
        subscriptions.polled(user(principal) + "|" + (page == null ? "" : page), parsed.known());
        return prices.snapshot(parsed.known(), parsed.unknown());
    }

    // The stream ends after app.live.stream-timeout-ms (15 minutes by default); the page reconnects
    // at once, which also re-checks the sign-in.
    @GetMapping("/stream")
    public ResponseEntity<SseEmitter> stream(@RequestParam(name = "symbols", required = false) String symbols,
                                             @RequestParam(name = "client", required = false) String client,
                                             Principal principal, HttpServletRequest request,
                                             HttpServletResponse response) {
        Symbols parsed = parse(symbols);
        SseEmitter emitter = new SseEmitter(streamTimeoutMs);
        LiveStream stream = streams.open(user(principal), clientId(client), parsed.known(), LiveEventSink.of(emitter));
        emitter.onCompletion(() -> streams.closed(stream));
        emitter.onError(error -> streams.closed(stream));
        emitter.onTimeout(() -> streams.close(stream));
        SIGN_IN_FOR_ASYNC.saveContext(SecurityContextHolder.getContext(), request, response);
        streams.sendSnapshot(stream, prices.snapshot(parsed.known(), parsed.unknown()));
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                .header("X-Accel-Buffering", "no")
                .body(emitter);
    }

    // { "message": "..." }, the error shape the frontend already reads.
    @ExceptionHandler(LiveRequestException.class)
    public ResponseEntity<Map<String, String>> refused(LiveRequestException e) {
        ResponseEntity.BodyBuilder answer = ResponseEntity.status(e.getStatus()).contentType(MediaType.APPLICATION_JSON);
        if (e.getStatus() == HttpStatus.TOO_MANY_REQUESTS || e.getStatus() == HttpStatus.SERVICE_UNAVAILABLE) {
            answer.header(HttpHeaders.RETRY_AFTER, "5");
        }
        return answer.body(Map.of("message", e.getMessage()));
    }

    // Upper-cases, drops blanks and repeats, and splits the tickers into ones in the stock pool (or
    // drafted in an active league) and unknown ones. A malformed ticker or too many is a 400.
    private Symbols parse(String raw) {
        Set<String> tickers = new LinkedHashSet<>();
        if (raw != null) {
            for (String part : raw.split(",")) {
                String ticker = part.trim().toUpperCase(Locale.ROOT);
                if (ticker.isEmpty()) {
                    continue;
                }
                if (!TICKER.matcher(ticker).matches()) {
                    String shown = ticker.length() > 12 ? ticker.substring(0, 12) + "..." : ticker;
                    throw new LiveRequestException(HttpStatus.BAD_REQUEST, "\"" + shown + "\" is not a ticker.");
                }
                tickers.add(ticker);
            }
        }
        if (tickers.isEmpty()) {
            throw new LiveRequestException(HttpStatus.BAD_REQUEST, "Name at least one ticker, e.g. ?symbols=AAPL,MSFT.");
        }
        if (tickers.size() > MAX_SYMBOLS_PER_REQUEST) {
            throw new LiveRequestException(HttpStatus.BAD_REQUEST,
                    "Ask for at most " + MAX_SYMBOLS_PER_REQUEST + " tickers at a time.");
        }
        List<String> known = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        for (String ticker : tickers) {
            if (closes.isInPool(ticker) || subscriptions.isDrafted(ticker)) {
                known.add(ticker);
            } else {
                unknown.add(ticker);
            }
        }
        return new Symbols(known, unknown);
    }

    private static String user(Principal principal) {
        return principal.getName().toLowerCase(Locale.ROOT);
    }

    // A malformed id is ignored rather than refused: it only affects stream replacement.
    private static String clientId(String client) {
        return client != null && CLIENT_ID.matcher(client).matches() ? client : null;
    }
}
