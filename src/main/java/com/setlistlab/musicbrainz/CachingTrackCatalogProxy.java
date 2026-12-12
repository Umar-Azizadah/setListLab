package com.setlistlab.musicbrainz;

import com.setlistlab.contracts.ResolutionStatus;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class CachingTrackCatalogProxy implements TrackCatalog {
    private static final int CAPACITY = 100;
    private final TrackCatalog delegate;
    private final Map<TrackKey, CatalogResolution> successfulCache = new LinkedHashMap<>(16, 0.75f, true);

    public CachingTrackCatalogProxy(TrackCatalog delegate) { this.delegate = Objects.requireNonNull(delegate); }

    @Override
    public synchronized CatalogResolution resolve(String title, String artist) {
        TrackKey key = new TrackKey(title, artist);
        CatalogResolution cached = successfulCache.get(key);
        if (cached != null) return cached;
        CatalogResolution result = Objects.requireNonNull(delegate.resolve(title, artist));
        if (result.status() == ResolutionStatus.RESOLVED) {
            successfulCache.put(key, result);
            if (successfulCache.size() > CAPACITY) successfulCache.remove(successfulCache.keySet().iterator().next());
        }
        return result;
    }
}
