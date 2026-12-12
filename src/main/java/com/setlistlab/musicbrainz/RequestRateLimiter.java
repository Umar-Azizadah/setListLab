package com.setlistlab.musicbrainz;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** One production instance spaces all worker HTTP starts, including failed requests. */
final class RequestRateLimiter {
    private final long spacingNanos;
    private boolean started;
    private long lastStart;

    RequestRateLimiter() { this(Duration.ofMillis(1100)); }

    // Local fixture tests may use zero spacing; production always uses the default.
    RequestRateLimiter(Duration spacing) {
        if (spacing.isNegative()) throw new IllegalArgumentException("Negative spacing");
        spacingNanos = spacing.toNanos();
    }

    synchronized void awaitNext() throws InterruptedException {
        if (started) {
            long remaining;
            while ((remaining = spacingNanos - (System.nanoTime() - lastStart)) > 0) {
                TimeUnit.NANOSECONDS.sleep(remaining);
            }
        }
        lastStart = System.nanoTime();
        started = true;
    }
}
