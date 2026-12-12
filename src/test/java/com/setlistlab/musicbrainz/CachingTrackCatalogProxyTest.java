package com.setlistlab.musicbrainz;

import com.setlistlab.contracts.UnresolvedReason;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CachingTrackCatalogProxyTest {
    @Test void normalizationSharesSuccessfulKeysButPreservesVersionsAndAccents() {
        AtomicInteger calls = new AtomicInteger();
        var cache = new CachingTrackCatalogProxy((t,a) -> { calls.incrementAndGet(); return CatalogResolution.resolved(123456); });
        assertEquals(cache.resolve(" Café  Song "," ARTIST "),cache.resolve("cafe\u0301\u00a0song","artist"));
        assertEquals(1,calls.get());
        cache.resolve("Cafe Song","Artist");
        cache.resolve("Café Song (live)","Artist");
        assertEquals(3,calls.get());
    }

    @Test void structuredKeysDoNotCollideWhenFieldsContainSeparators() {
        AtomicInteger calls = new AtomicInteger();
        var cache = new CachingTrackCatalogProxy((t,a) -> { calls.incrementAndGet(); return CatalogResolution.resolved(1); });
        cache.resolve("a|b","c");
        cache.resolve("a","b|c");
        assertEquals(2,calls.get());
    }

    @Test void evictsLeastRecentlyUsedAfterOneHundredSuccessfulKeys() {
        AtomicInteger calls = new AtomicInteger();
        var cache = new CachingTrackCatalogProxy((t,a) -> { calls.incrementAndGet(); return CatalogResolution.resolved(1); });
        for (int i=0;i<100;i++) cache.resolve("Song " + i,"Artist");
        cache.resolve("Song 0","Artist"); // Touch oldest; Song 1 is now least recently used.
        cache.resolve("Song 100","Artist");
        cache.resolve("Song 0","Artist");
        assertEquals(101,calls.get());
        cache.resolve("Song 1","Artist");
        assertEquals(102,calls.get());
    }

    @Test void unresolvedResponsesAreNeverCached() {
        for (UnresolvedReason reason : UnresolvedReason.values()) {
            AtomicInteger calls = new AtomicInteger();
            var cache = new CachingTrackCatalogProxy((t,a) -> {
                return calls.getAndIncrement() == 0 ? CatalogResolution.unresolved(reason) : CatalogResolution.resolved(50);
            });
            assertEquals(reason,cache.resolve("Song","Artist").reason());
            assertEquals(50L,cache.resolve("Song","Artist").durationMs());
            cache.resolve("Song","Artist");
            assertEquals(2,calls.get());
        }
    }
}
