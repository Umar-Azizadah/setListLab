package com.setlistlab.messaging;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.AmqpConnectException;
import static org.junit.jupiter.api.Assertions.*;

class ConfirmedMessagePublisherTest {
    @Test void requiresConfirmationAndNoReturnWithPersistentCorrelatedJson() {
        UUID id = UUID.randomUUID();
        RabbitTemplate template = new RabbitTemplate() {
            @Override public void send(String exchange,String routingKey,Message message,CorrelationData data) {
                assertEquals("",exchange); assertEquals("analysis.requests",routingKey);
                assertEquals(id.toString(),message.getMessageProperties().getCorrelationId());
                assertEquals("application/json",message.getMessageProperties().getContentType());
                assertEquals(MessageDeliveryMode.PERSISTENT,message.getMessageProperties().getDeliveryMode());
                data.getFuture().complete(new CorrelationData.Confirm(true,null));
            }
        };
        new ConfirmedMessagePublisher(template,100).publish("analysis.requests",id,new byte[0]);
    }
    @Test void rejectsNackReturnTimeoutAndConnectionFailure() {
        for (String mode : new String[]{"nack","return","timeout","connection"}) {
            RabbitTemplate template = new RabbitTemplate() {
                @Override public void send(String e,String r,Message m,CorrelationData c) {
                    if (mode.equals("connection")) throw new AmqpConnectException(new java.net.ConnectException());
                    if (mode.equals("timeout")) return;
                    if (mode.equals("return")) c.setReturned(new ReturnedMessage(m,312,"NO_ROUTE",e,r));
                    c.getFuture().complete(new CorrelationData.Confirm(!mode.equals("nack"),null));
                }
            };
            var failure = assertThrows(PublisherFailure.class,() -> new ConfirmedMessagePublisher(template,5).publish("analysis.requests",UUID.randomUUID(),new byte[0]));
            assertEquals(mode.equals("timeout"),failure.acceptanceUncertain());
        }
    }
}
