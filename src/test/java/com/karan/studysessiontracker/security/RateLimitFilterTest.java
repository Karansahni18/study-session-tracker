package com.karan.studysessiontracker.security;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimitFilterTest {

    private final RateLimitFilter.Rule rule = new RateLimitFilter.Rule("/api/auth/login", 3, Duration.ofMinutes(1));
    private final RateLimitFilter filter = new RateLimitFilter(List.of(rule));

    @Test
    void tryAcquire_allowsUpToTheLimit_thenBlocksUntilTheWindowEnds() {
        long start = 1_000_000L;

        assertEquals(0, filter.tryAcquire(rule, "1.1.1.1", start));
        assertEquals(0, filter.tryAcquire(rule, "1.1.1.1", start + 10));
        assertEquals(0, filter.tryAcquire(rule, "1.1.1.1", start + 20));

        long retryAfter = filter.tryAcquire(rule, "1.1.1.1", start + 30);
        assertTrue(retryAfter > 0 && retryAfter <= 60, "retry-after was " + retryAfter);

        assertEquals(0, filter.tryAcquire(rule, "1.1.1.1", start + 60_001));
    }

    @Test
    void tryAcquire_countsEachAddressSeparately() {
        long now = 5_000_000L;
        for (int i = 0; i < 3; i++) {
            filter.tryAcquire(rule, "1.1.1.1", now);
        }

        assertTrue(filter.tryAcquire(rule, "1.1.1.1", now) > 0);
        assertEquals(0, filter.tryAcquire(rule, "2.2.2.2", now));
    }
}
