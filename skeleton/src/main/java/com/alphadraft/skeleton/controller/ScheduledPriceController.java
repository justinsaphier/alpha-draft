package com.alphadraft.skeleton.controller;

import com.alphadraft.skeleton.price.PriceRefreshService;
import com.alphadraft.skeleton.price.PriceRefreshService.StartOutcome;
import com.alphadraft.skeleton.price.PriceRefreshStatus;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// The daily price refresh, for the GitHub Actions workflow (.github/workflows/daily-prices.yml).
// It has no user account, so instead of a sign-in it sends the shared secret app.prices.cron-token
// in the X-Cron-Token header. POST starts a refresh; GET reports progress, and the workflow keeps
// polling it so the free Render instance stays awake until the run is done.
//   no token configured -> 404 (the endpoint is off)   wrong or missing header -> 401
@RestController
@RequestMapping("/prices/scheduled")
public class ScheduledPriceController {

    static final String HEADER = "X-Cron-Token";

    private final PriceRefreshService refresh;
    private final byte[] token;

    public ScheduledPriceController(PriceRefreshService refresh,
                                    @Value("${app.prices.cron-token:}") String token) {
        this.refresh = refresh;
        this.token = token == null ? new byte[0] : token.trim().getBytes(StandardCharsets.UTF_8);
    }

    // 202 when the refresh starts, 409 when one is already running, 503 when no API key is set.
    @PostMapping
    public ResponseEntity<PriceRefreshStatus> start(@RequestHeader(value = HEADER, required = false) String given) {
        HttpStatus denied = check(given);
        if (denied != null) {
            return ResponseEntity.status(denied).build();
        }
        StartOutcome outcome = refresh.start();
        HttpStatus status = switch (outcome) {
            case STARTED -> HttpStatus.ACCEPTED;
            case ALREADY_RUNNING -> HttpStatus.CONFLICT;
            case NOT_CONFIGURED -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        return ResponseEntity.status(status).body(refresh.status());
    }

    @GetMapping
    public ResponseEntity<PriceRefreshStatus> status(@RequestHeader(value = HEADER, required = false) String given) {
        HttpStatus denied = check(given);
        if (denied != null) {
            return ResponseEntity.status(denied).build();
        }
        return ResponseEntity.ok(refresh.status());
    }

    // null when the caller may go on, otherwise the status to answer with.
    private HttpStatus check(String given) {
        if (token.length == 0) {
            return HttpStatus.NOT_FOUND;
        }
        if (given == null || !MessageDigest.isEqual(token, given.trim().getBytes(StandardCharsets.UTF_8))) {
            return HttpStatus.UNAUTHORIZED;
        }
        return null;
    }
}
