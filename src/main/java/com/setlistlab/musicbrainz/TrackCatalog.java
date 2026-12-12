package com.setlistlab.musicbrainz;

public interface TrackCatalog {
    CatalogResolution resolve(String title, String artist);
}
