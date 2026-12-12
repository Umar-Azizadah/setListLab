package com.setlistlab.contracts;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Objects;
import java.util.UUID;

public record SetlistEntry(UUID entryId, String title, String artist,
                           @JsonProperty(required = true) boolean locked) {
    public SetlistEntry {
        Objects.requireNonNull(entryId, "entryId is required");
        title = validText(title, "title");
        artist = validText(artist, "artist");
    }

    static String validText(String value, String field) {
        if (value == null) throw new IllegalArgumentException(field + " is required");
        String trimmed = value.strip();
        if (trimmed.isBlank() || trimmed.codePointCount(0, trimmed.length()) > 200) {
            throw new IllegalArgumentException(field + " must contain 1–200 characters");
        }
        return trimmed;
    }
}
