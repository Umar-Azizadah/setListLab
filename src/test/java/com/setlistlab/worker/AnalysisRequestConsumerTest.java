package com.setlistlab.worker;

import com.rabbitmq.client.*;
import com.setlistlab.analysis.*;
import com.setlistlab.contracts.*;
import com.setlistlab.messaging.*;
import com.setlistlab.support.Fixtures;
import com.setlistlab.musicbrainz.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.amqp.RabbitProperties;
import static org.junit.jupiter.api.Assertions.*;

class AnalysisRequestConsumerTest {
    @Test void commandRunsBetweenStartedAndConfirmedTerminalBeforeAck() throws Exception { exercise(false); }
    @Test void unconfirmedTerminalIsNeverAcknowledged() throws Exception { exercise(true); }
    @Test void unconfirmedStartedDoesNotExecuteOrAcknowledge() {
        var calls = new AtomicInteger();
        var harness = harness((t,a) -> { calls.incrementAndGet(); return CatalogResolution.resolved(1000); },"AnalysisStarted");
        assertThrows(PublisherFailure.class,() -> harness.consumer.handle(harness.channel,harness.delivery(null)));
        assertEquals(List.of("AnalysisStarted"),harness.steps);
        assertEquals(0,calls.get());
    }
    @Test void confirmedFailedEventPrecedesAcknowledgement() throws Exception {
        var harness = harness((t,a) -> CatalogResolution.unresolved(UnresolvedReason.LOOKUP_UNAVAILABLE),null);
        harness.consumer.handle(harness.channel,harness.delivery(null));
        assertEquals(List.of("AnalysisStarted","AnalysisFailed","ack"),harness.steps);
        assertEquals("LOOKUP_OUTAGE",harness.published.get(1).path("error").path("code").asText());
    }
    @Test void identifiableMalformedRequestConfirmsFailureBeforeReject() throws Exception {
        var calls = new AtomicInteger();
        var harness = harness((t,a) -> { calls.incrementAndGet(); return CatalogResolution.resolved(1000); },null);
        harness.consumer.handle(harness.channel,harness.delivery(harness.malformedRequest()));
        assertEquals(List.of("AnalysisFailed","reject"),harness.steps);
        assertEquals("INVALID_MESSAGE",harness.published.getFirst().path("error").path("code").asText());
        assertEquals(harness.request.reportId().toString(),harness.published.getFirst().path("reportId").asText());
        assertEquals(0,calls.get());
    }
    @Test void unrecoverableMalformedRequestRejectsWithoutPublishing() throws Exception {
        var harness = harness((t,a) -> { throw new AssertionError("Malformed input must not reach analysis"); },null);
        harness.consumer.handle(harness.channel,harness.delivery("not JSON".getBytes(StandardCharsets.UTF_8)));
        assertEquals(List.of("reject"),harness.steps);
        assertTrue(harness.published.isEmpty());
    }
    @Test void unconfirmedMalformedFailureIsNeitherAcknowledgedNorRejected() {
        var harness = harness((t,a) -> { throw new AssertionError("Malformed input must not reach analysis"); },"AnalysisFailed");
        assertThrows(PublisherFailure.class,() -> harness.consumer.handle(harness.channel,harness.delivery(harness.malformedRequest())));
        assertEquals(List.of("AnalysisFailed"),harness.steps);
    }

    private Harness harness(TrackCatalog catalog,String failType) {
        var steps = new ArrayList<String>(); var published = new ArrayList<JsonNode>(); var codec = new WireCodec();
        RabbitTemplate template = new RabbitTemplate() {
            @Override public void send(String exchange,String queue,Message message,CorrelationData correlation) {
                var body = codec.readBody(message.getBody()); published.add(body);
                String type = body.path("messageType").asText(); steps.add(type);
                correlation.getFuture().complete(new CorrelationData.Confirm(!type.equals(failType),null));
            }
        };
        Channel channel = (Channel) Proxy.newProxyInstance(Channel.class.getClassLoader(),new Class<?>[]{Channel.class},(proxy,method,args) -> {
            if (method.getName().equals("basicAck")) { assertEquals(false,args[1]); steps.add("ack"); }
            if (method.getName().equals("basicReject")) { assertEquals(false,args[1]); steps.add("reject"); }
            return null;
        });
        var facade = new SetlistAnalysisFacade(catalog,new ExhaustiveCutSelectionStrategy());
        var consumer = new AnalysisRequestConsumer(new RabbitProperties(),new AnalysisJobProcessor(facade),new EventPublisher(new ConfirmedMessagePublisher(template,100),codec),codec);
        return new Harness(consumer,channel,codec,new AnalysisRequested(UUID.randomUUID(),Fixtures.snapshot(3000,Set.of(),3)),steps,published);
    }
    private record Harness(AnalysisRequestConsumer consumer,Channel channel,WireCodec codec,AnalysisRequested request,
                           List<String> steps,List<JsonNode> published) {
        Delivery delivery(byte[] override) {
            return new Delivery(new Envelope(1,false,"","analysis.requests"),new AMQP.BasicProperties.Builder()
                    .correlationId(request.reportId().toString()).contentType("application/json").build(),override == null ? codec.writeRequest(request) : override);
        }
        byte[] malformedRequest() {
            return ("{\"messageType\":\"AnalysisRequested\",\"reportId\":\"" + request.reportId() + "\",\"snapshot\":{}}")
                    .getBytes(StandardCharsets.UTF_8);
        }
    }
    private void exercise(boolean failTerminal) throws Exception {
        var events = new ArrayList<String>(); var codec = new WireCodec();
        RabbitTemplate template = new RabbitTemplate() {
            @Override public void send(String e,String r,Message m,CorrelationData c) {
                String type = codec.readBody(m.getBody()).path("messageType").asText(); events.add(type);
                c.getFuture().complete(new CorrelationData.Confirm(!(failTerminal && type.equals("AnalysisCompleted")),null));
            }
        };
        Channel channel = (Channel) Proxy.newProxyInstance(Channel.class.getClassLoader(),new Class<?>[]{Channel.class},(proxy,method,args) -> {
            if (method.getName().equals("basicAck")) events.add("ack");
            if (method.getName().equals("basicReject")) events.add("reject");
            return null;
        });
        var facade = new SetlistAnalysisFacade((t,a) -> com.setlistlab.musicbrainz.CatalogResolution.resolved(1000),new ExhaustiveCutSelectionStrategy());
        var consumer = new AnalysisRequestConsumer(new RabbitProperties(),new AnalysisJobProcessor(facade),new EventPublisher(new ConfirmedMessagePublisher(template,100),codec),codec);
        var request = new AnalysisRequested(UUID.randomUUID(),Fixtures.snapshot(3000,Set.of(),3));
        var delivery = new Delivery(new Envelope(1,false,"","analysis.requests"),new AMQP.BasicProperties.Builder()
                .correlationId(request.reportId().toString()).contentType("application/json").build(),codec.writeRequest(request));
        if (failTerminal) assertThrows(PublisherFailure.class,() -> consumer.handle(channel,delivery)); else consumer.handle(channel,delivery);
        assertEquals(failTerminal ? List.of("AnalysisStarted","AnalysisCompleted") : List.of("AnalysisStarted","AnalysisCompleted","ack"),events);
    }
}
