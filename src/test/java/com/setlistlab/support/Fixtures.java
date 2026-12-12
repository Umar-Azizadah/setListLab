package com.setlistlab.support;

import com.setlistlab.contracts.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

public final class Fixtures {
    private Fixtures() { }
    public static SetlistSnapshot snapshot(long limit, Set<Integer> locked, int count) {
        return new SetlistSnapshot("Fixture", limit, IntStream.range(0, count)
                .mapToObj(i -> new SetlistEntry(UUID.nameUUIDFromBytes(("entry-" + i).getBytes(StandardCharsets.UTF_8)),
                        "Track " + i, "Artist", locked.contains(i))).toList());
    }
    public static List<TrackResolution> resolved(SetlistSnapshot snapshot, long... durations) {
        if (durations.length != snapshot.entries().size()) throw new IllegalArgumentException();
        return IntStream.range(0, durations.length).mapToObj(i -> new TrackResolution(
                snapshot.entries().get(i).entryId(), ResolutionStatus.RESOLVED, durations[i], null)).toList();
    }
}
