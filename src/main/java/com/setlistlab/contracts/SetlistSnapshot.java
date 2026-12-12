package com.setlistlab.contracts;

import java.util.HashSet;
import java.util.List;

public record SetlistSnapshot(String name, long timeLimitMs, List<SetlistEntry> entries) {
    public SetlistSnapshot {
        name = SetlistEntry.validText(name, "name");
        if (timeLimitMs < 1 || timeLimitMs > 86_400_000) {
            throw new IllegalArgumentException("timeLimitMs must be between 1 and 86400000");
        }
        if (entries == null || entries.size() < 3 || entries.size() > 5) {
            throw new IllegalArgumentException("A submission requires 3–5 entries");
        }
        entries = List.copyOf(entries);
        if (new HashSet<>(entries.stream().map(SetlistEntry::entryId).toList()).size() != entries.size()) {
            throw new IllegalArgumentException("Entry IDs must be unique");
        }
    }
}
