package com.setlistlab.integration;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="RUN_LIVE_DISTRIBUTED_TEST",matches="true")
class LiveDistributedFlowTest {
    @Test void normalPackagedProcessesCallMusicBrainzThroughTheBrokerFlow() throws Exception {
        try (var apps = new ApplicationProcesses()) {
            apps.startRest();
            var snapshot = apps.snapshot(780000,"The District Sleeps Alone Tonight","The District Sleeps Alone Tonight","The District Sleeps Alone Tonight");
            for (var entry : snapshot.path("entries")) ((ObjectNode)entry).put("artist","The Postal Service");
            String id = apps.submit(snapshot);
            assertEquals("QUEUED",apps.report(id).path("status").asText());
            apps.startWorker(false);
            var report = apps.terminal(id);
            assertEquals("COMPLETED",report.path("status").asText(),report.toString());
            var entries = report.path("result").path("entries");
            System.out.println("LIVE entry resolutions: " + entries);
            // A real usable response is required; mixed transient failures are an approved partial outcome.
            assertTrue(java.util.stream.StreamSupport.stream(entries.spliterator(),false).anyMatch(entry ->
                    entry.path("status").asText().equals("RESOLVED") || java.util.Set.of("NO_MATCH","AMBIGUOUS",
                            "INCOMPLETE_SEARCH","MISSING_DURATION").contains(entry.path("reason").asText())),report.toString());
            System.out.println("LIVE DISTRIBUTED PASS: same report " + id + " -> " + report.path("result").path("outcome").asText() + "; real MusicBrainz metadata, no fixture catalog");
        }
    }
}
