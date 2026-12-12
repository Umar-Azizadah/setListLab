package com.setlistlab.musicbrainz;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

record TrackKey(String title, String artist) {
    private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
    TrackKey {
        title = normalize(title);
        artist = normalize(artist);
    }
    static String normalize(String value) {
        return WHITESPACE.matcher(Normalizer.normalize(Objects.requireNonNull(value), Normalizer.Form.NFC))
                .replaceAll(" ").strip().toLowerCase(Locale.ROOT);
    }
}
