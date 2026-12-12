package com.setlistlab.worker;

import com.setlistlab.analysis.ExhaustiveCutSelectionStrategy;
import com.setlistlab.analysis.SetlistAnalysisFacade;
import com.setlistlab.musicbrainz.CachingTrackCatalogProxy;
import com.setlistlab.musicbrainz.MusicBrainzAdapter;
import com.setlistlab.musicbrainz.TrackCatalog;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class AnalysisConfiguration {
    @Bean
    TrackCatalog trackCatalog(@Value("${setlistlab.musicbrainz.contact}") String contact) {
        return new CachingTrackCatalogProxy(new MusicBrainzAdapter(contact));
    }

    @Bean
    SetlistAnalysisFacade setlistAnalysisFacade(TrackCatalog catalog) {
        return new SetlistAnalysisFacade(catalog, new ExhaustiveCutSelectionStrategy());
    }
}
