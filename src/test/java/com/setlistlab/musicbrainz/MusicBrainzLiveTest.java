package com.setlistlab.musicbrainz;

import com.setlistlab.contracts.UnresolvedReason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in evidence of the real API, never a dependency of normal unit tests. */
@EnabledIfEnvironmentVariable(named="MUSICBRAINZ_LIVE_TEST",matches="true")
class MusicBrainzLiveTest {
    @Test void callsPublicMusicBrainzUsingTheProductionAdapter() {
        String contact = System.getenv().getOrDefault("MUSICBRAINZ_CONTACT","https://github.com/Umar-Azizadah/setListLab");
        var result = new MusicBrainzAdapter(contact).resolve("The District Sleeps Alone Tonight","The Postal Service");
        System.out.println("LIVE MusicBrainz production adapter: " + result);
        assertNotEquals(UnresolvedReason.LOOKUP_UNAVAILABLE,result.reason(),"Live metadata could not be retrieved; inspect network/API availability");
    }
}
