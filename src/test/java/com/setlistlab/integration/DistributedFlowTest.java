package com.setlistlab.integration;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.setlistlab.contracts.*;
import com.setlistlab.messaging.WireCodec;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="RUN_BROKER_TESTS",matches="true")
class DistributedFlowTest {
    @Test void realRestAndWorkerJvmsCommunicateThroughRabbitMq() throws Exception {
        try (var apps = new ApplicationProcesses()) {
            apps.startRest();
            var input = apps.snapshot(780000,"Opener","Middle one","Middle two","Cut me");
            for (int i=0;i<3;i++) ((ObjectNode)input.path("entries").get(i)).put("locked",true);
            String id = apps.submit(input);
            assertEquals("QUEUED",apps.report(id).path("status").asText());
            var queued = apps.channel.basicGet("analysis.requests",false);
            assertNotNull(queued); assertEquals(id,queued.getProps().getCorrelationId());
            assertEquals(2,queued.getProps().getDeliveryMode()); assertEquals("application/json",queued.getProps().getContentType());
            assertEquals("AnalysisRequested",apps.mapper.readTree(queued.getBody()).path("messageType").asText());
            apps.channel.basicNack(queued.getEnvelope().getDeliveryTag(),false,true);
            Thread.sleep(1100);
            assertEquals("QUEUED",apps.report(id).path("status").asText());
            apps.startWorker(true);
            var complete = apps.terminal(id); var result = complete.path("result");
            assertEquals("COMPLETED",complete.path("status").asText()); assertEquals("CUTS_SUGGESTED",result.path("outcome").asText());
            assertEquals(910000,result.path("knownRuntimeMs").longValue()); assertEquals(740000,result.path("resultingRuntimeMs").longValue());
            assertEquals(input.path("entries").get(3).path("entryId").asText(),result.path("removalEntryIds").get(0).asText());
            assertEquals(apps.mapper.readTree(input.toString()),complete.path("snapshot"));
            ApplicationProcesses.await(() -> { try { return apps.channel.queueDeclarePassive("analysis.requests").getMessageCount()==0; } catch (Exception e) { return false; } },"acknowledged request");
            System.out.println("BROKER PASS: queued with worker stopped -> same report completed; persistent JSON correlation; 15:10 -> 12:20; requests acknowledged");

            var partial = apps.terminal(apps.submit(apps.snapshot(780000,"Opener","Ambiguous","Missing")));
            var estimated = apps.terminal(apps.submit(apps.snapshot(2000,"Estimate","Estimate","Estimate")));
            assertEquals("CUTS_SUGGESTED",estimated.path("result").path("outcome").asText());
            assertEquals(3000,estimated.path("result").path("knownRuntimeMs").longValue());
            assertEquals(2000,estimated.path("result").path("resultingRuntimeMs").longValue());
            estimated.path("result").path("entries").forEach(entry -> assertTrue(entry.path("multipleMatchEstimate").booleanValue()));
            assertEquals("UNRESOLVED_TRACKS",partial.path("result").path("outcome").asText());
            assertEquals(260000,partial.path("result").path("knownRuntimeMs").longValue());
            assertTrue(partial.path("result").path("removalEntryIds").isEmpty());
            var outage = apps.terminal(apps.submit(apps.snapshot(780000,"Outage","Outage","Outage")));
            assertEquals("FAILED",outage.path("status").asText()); assertEquals("LOOKUP_OUTAGE",outage.path("error").path("code").asText());
            var locked = apps.snapshot(1000,"Opener","Middle one","Middle two");
            ((ObjectNode)locked.path("entries").get(0)).put("locked",true);
            assertEquals("NO_VALID_SOLUTION",apps.terminal(apps.submit(locked)).path("result").path("outcome").asText());
            var tie = apps.terminal(apps.submit(apps.snapshot(480000,"Equal","Equal","Equal")));
            assertEquals(tie.path("snapshot").path("entries").get(0).path("entryId"),tie.path("result").path("removalEntryIds").get(0));
            var empty = apps.terminal(apps.submit(apps.snapshot(1,"Equal","Equal","Equal")));
            assertEquals(0,empty.path("result").path("resultingRuntimeMs").longValue());
            var bad = input.deepCopy().put("timeLimitMs","780000"); assertEquals(400,apps.post(bad).statusCode());
            assertEquals(400,apps.get("/api/reports/not-a-uuid").statusCode());
            assertEquals(404,apps.get("/api/reports/"+UUID.randomUUID()).statusCode());
            assertEquals(404,apps.get("/missing-resource.css").statusCode());
            assertEquals(405,apps.get("/api/analyses").statusCode());
            System.out.println("BROKER PASS: partial, outage, locked infeasibility, ties, empty result and REST validation");

            WireCodec codec = new WireCodec();
            apps.publish("analysis.events",UUID.fromString(id),codec.writeEvent(AnalysisEvent.started(UUID.fromString(id))));
            apps.publish("analysis.events",UUID.fromString(id),codec.writeEvent(AnalysisEvent.failed(UUID.fromString(id),ReportError.of("ANALYSIS_ERROR"),null)));
            UUID unknown = UUID.randomUUID(); apps.publish("analysis.events",unknown,codec.writeEvent(AnalysisEvent.started(unknown)));
            apps.publish("analysis.requests",UUID.randomUUID(),"not JSON".getBytes(StandardCharsets.UTF_8));
            ApplicationProcesses.await(() -> { try { return apps.channel.queueDeclarePassive("analysis.events").getMessageCount()==0 && apps.channel.queueDeclarePassive("analysis.requests").getMessageCount()==0; } catch (Exception e) { return false; } },"duplicate/invalid deliveries drained");
            assertEquals(complete,apps.report(id));
            apps.stopWorker();
            String invalidId = apps.submit(apps.snapshot(780000,"Equal","Equal","Equal"));
            var invalidEvent = apps.mapper.createObjectNode().put("messageType","Unknown").put("reportId",invalidId);
            apps.publish("analysis.events",UUID.fromString(invalidId),apps.mapper.writeValueAsBytes(invalidEvent));
            assertEquals("INVALID_MESSAGE",apps.terminal(invalidId).path("error").path("code").asText());
            apps.stopRest(); apps.startRest();
            assertEquals(404,apps.get("/api/reports/"+id).statusCode());
            apps.startWorker(true); // Previously queued input completes as an unknown report after restart.
            ApplicationProcesses.await(() -> { try { return apps.channel.queueDeclarePassive("analysis.requests").getMessageCount()==0; } catch (Exception e) { return false; } },"orphan request processed");
            assertEquals(404,apps.get("/api/reports/"+invalidId).statusCode());
            System.out.println("BROKER PASS: duplicate/delayed/unknown/invalid events, poison rejection, report loss on REST restart");
            String publicationFailure = apps.submit(apps.snapshot(5000,"Slow","Slow","Slow"));
            ApplicationProcesses.await(() -> { try { return apps.report(publicationFailure).path("status").asText().equals("PROCESSING"); } catch (Exception e) { return false; } },"Started event before terminal failure");
            apps.channel.queueDelete("analysis.events"); // Deliberately make the terminal publication unroutable.
            ApplicationProcesses.await(() -> {
                try { var queue = apps.channel.queueDeclarePassive("analysis.requests"); return queue.getConsumerCount()==0 && queue.getMessageCount()==1; }
                catch (Exception e) { return false; }
            },"unconfirmed work requeued and consumer stopped");
            assertEquals("PROCESSING",apps.report(publicationFailure).path("status").asText());
            System.out.println("BROKER PASS: terminal publication returned -> consumer stopped without ack; request available for explicit restart");
        }
    }
}
