package com.setlistlab.messaging;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/** A broker confirm and absence of a mandatory return are both required. */
public final class ConfirmedMessagePublisher {
    private final RabbitTemplate template;
    private final long confirmationTimeoutMs;
    public ConfirmedMessagePublisher(RabbitTemplate template, long timeoutMs) {
        if (timeoutMs <= 0) throw new IllegalArgumentException("Confirmation timeout must be positive");
        this.template = template;
        confirmationTimeoutMs = timeoutMs;
        template.setMandatory(true);
    }
    public void publish(String queue, UUID reportId, byte[] body) {
        MessageProperties properties = new MessageProperties();
        properties.setContentType("application/json");
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        properties.setCorrelationId(reportId.toString());
        CorrelationData correlation = new CorrelationData(UUID.randomUUID().toString());
        try {
            template.send("",queue,new Message(body,properties),correlation);
            var confirm = correlation.getFuture().get(confirmationTimeoutMs,TimeUnit.MILLISECONDS);
            if (!confirm.isAck() || correlation.getReturned() != null) throw new PublisherFailure(false,null);
        } catch (PublisherFailure known) { throw known; }
        catch (TimeoutException timeout) { throw new PublisherFailure(true,timeout); }
        catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new PublisherFailure(true,interrupted);
        } catch (Exception unavailable) { throw new PublisherFailure(false,unavailable); }
    }
}
