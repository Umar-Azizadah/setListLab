package com.setlistlab.worker;

import com.rabbitmq.client.*;
import com.setlistlab.analysis.*;
import com.setlistlab.contracts.*;
import com.setlistlab.messaging.*;
import com.setlistlab.support.Fixtures;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.amqp.RabbitProperties;
import static org.junit.jupiter.api.Assertions.*;

class AnalysisRequestConsumerTest {
    @Test void commandRunsBetweenStartedAndConfirmedTerminalBeforeAck() throws Exception { exercise(false); }
    @Test void unconfirmedTerminalIsNeverAcknowledged() throws Exception { exercise(true); }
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
        var consumer = new AnalysisRequestConsumer(new RabbitProperties(),facade,new EventPublisher(new ConfirmedMessagePublisher(template,100),codec),codec);
        var request = new AnalysisRequested(UUID.randomUUID(),Fixtures.snapshot(3000,Set.of(),3));
        var delivery = new Delivery(new Envelope(1,false,"","analysis.requests"),new AMQP.BasicProperties.Builder()
                .correlationId(request.reportId().toString()).contentType("application/json").build(),codec.writeRequest(request));
        if (failTerminal) assertThrows(PublisherFailure.class,() -> consumer.handle(channel,delivery)); else consumer.handle(channel,delivery);
        assertEquals(failTerminal ? List.of("AnalysisStarted","AnalysisCompleted") : List.of("AnalysisStarted","AnalysisCompleted","ack"),events);
    }
}
