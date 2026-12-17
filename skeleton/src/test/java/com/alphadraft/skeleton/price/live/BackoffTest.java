package com.alphadraft.skeleton.price.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class BackoffTest {

    private final Backoff backoff = new Backoff(Duration.ofSeconds(1), Duration.ofSeconds(60));

    @Test
    void eachRetryWaitsBetweenHalfAndAllOfADoublingCeiling() {
        assertEquals(Duration.ofMillis(500), backoff.delay(0, 0.0));
        assertEquals(Duration.ofMillis(1000), backoff.delay(0, 1.0));
        assertEquals(Duration.ofMillis(1000), backoff.delay(1, 0.0));
        assertEquals(Duration.ofMillis(2000), backoff.delay(2, 0.0));
        assertEquals(Duration.ofMillis(6000), backoff.delay(3, 0.5));
    }

    @Test
    void theCeilingStopsAtTheMaximum() {
        assertEquals(Duration.ofSeconds(30), backoff.delay(6, 0.0));
        assertEquals(Duration.ofSeconds(60), backoff.delay(6, 1.0));
        // Far past the cap the shift must not overflow.
        assertEquals(Duration.ofSeconds(30), backoff.delay(500, 0.0));
        assertEquals(Duration.ofSeconds(60), backoff.delay(Integer.MAX_VALUE, 1.0));
    }

    @Test
    void jitterStaysInsideTheWindow() {
        for (int attempt = 0; attempt < 10; attempt++) {
            for (double random = 0; random < 1; random += 0.1) {
                long millis = backoff.delay(attempt, random).toMillis();
                long ceiling = Math.min(60_000, 1000L << attempt);
                assertTrue(millis >= ceiling / 2 && millis <= ceiling, attempt + "/" + random + " -> " + millis);
            }
        }
    }

    @Test
    void outOfRangeInputsAreClamped() {
        assertEquals(Duration.ofMillis(500), backoff.delay(-3, -1));
        assertEquals(Duration.ofMillis(1000), backoff.delay(0, 7));
        assertThrows(IllegalArgumentException.class, () -> new Backoff(Duration.ZERO, Duration.ofSeconds(1)));
        assertThrows(IllegalArgumentException.class, () -> new Backoff(Duration.ofSeconds(2), Duration.ofSeconds(1)));
    }
}
