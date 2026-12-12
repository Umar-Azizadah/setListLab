package com.setlistlab.contracts;

import com.setlistlab.support.Fixtures;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SetlistSnapshotTest {
    @Test void enforcesBoundsAndIdentityWhileAllowingDuplicateSongs() {
        var snapshot = Fixtures.snapshot(1, Set.of(), 3);
        var mutable = new ArrayList<>(snapshot.entries());
        mutable.set(1, new SetlistEntry(mutable.get(1).entryId(), mutable.get(0).title(), "Artist", false));
        var copy = new SetlistSnapshot(" Name ",86_400_000,mutable);
        mutable.clear();
        assertEquals("Name", copy.name());
        assertEquals(3, copy.entries().size());
        assertThrows(IllegalArgumentException.class, () -> new SetlistSnapshot(" ",1,snapshot.entries()));
        assertThrows(IllegalArgumentException.class, () -> new SetlistSnapshot("Name",0,snapshot.entries()));
        assertThrows(IllegalArgumentException.class, () -> new SetlistSnapshot("Name",86_400_001,snapshot.entries()));
        assertThrows(IllegalArgumentException.class, () -> new SetlistSnapshot("Name",1,snapshot.entries().subList(0,2)));
        assertThrows(IllegalArgumentException.class, () -> new SetlistSnapshot("Name",1,List.of(snapshot.entries().get(0),snapshot.entries().get(0),snapshot.entries().get(2))));
        assertEquals(5, Fixtures.snapshot(1,Set.of(),5).entries().size());
        assertThrows(IllegalArgumentException.class, () -> Fixtures.snapshot(1,Set.of(),6));
    }

    @Test void countsUnicodeCodePointsRatherThanUtf16Units() {
        String emoji = new String(Character.toChars(0x1F3B5));
        assertDoesNotThrow(() -> new SetlistEntry(UUID.randomUUID(), emoji.repeat(200), "Artist", false));
        assertThrows(IllegalArgumentException.class, () -> new SetlistEntry(UUID.randomUUID(), emoji.repeat(201), "Artist", false));
    }
}
