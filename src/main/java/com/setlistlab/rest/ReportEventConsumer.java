package com.setlistlab.rest;

import com.rabbitmq.client.*;
import com.setlistlab.contracts.ReportError;
import com.setlistlab.messaging.*;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.amqp.RabbitProperties;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ReportEventConsumer {
    private static final Logger log = LoggerFactory.getLogger(ReportEventConsumer.class);
    private final RabbitProperties properties;
    private final ReportRepository repository;
    private final WireCodec codec;
    private ManualMessageConsumer consumer;
    public ReportEventConsumer(RabbitProperties properties, ReportRepository repository, WireCodec codec) {
        this.properties = properties; this.repository = repository; this.codec = codec;
    }
    @EventListener(ApplicationReadyEvent.class)
    public void start() throws IOException, TimeoutException {
        consumer = new ManualMessageConsumer(properties,"analysis.events",this::handle);
    }
    void handle(Channel channel, Delivery delivery) throws IOException {
        long tag = delivery.getEnvelope().getDeliveryTag();
        try {
            var body = codec.readBody(delivery.getBody());
            var id = codec.correlatedId(body,delivery.getProperties().getCorrelationId(),delivery.getProperties().getContentType());
            codec.eventType(body);
            var context = repository.find(id);
            if (context.isEmpty()) { log.info("Ignoring event for unknown report {}",id); channel.basicAck(tag,false); return; }
            var event = codec.readEvent(body,context.get().snapshot());
            switch (event.messageType()) {
                case "AnalysisStarted" -> context.get().onStarted();
                case "AnalysisCompleted" -> context.get().onCompleted(event.result());
                case "AnalysisFailed" -> context.get().onFailed(event.error(),event.result());
                default -> throw new IllegalArgumentException("Unknown event");
            }
            log.info("Recorded {} for {} -> {}",event.messageType(),id,context.get().view().status());
        } catch (IllegalArgumentException | ArithmeticException invalid) {
            codec.recoverId(delivery.getBody(),delivery.getProperties().getCorrelationId())
                    .flatMap(repository::find).ifPresent(c -> c.onFailed(ReportError.of("INVALID_MESSAGE"),null));
            log.warn("Rejected invalid report event");
            channel.basicReject(tag,false);
            return;
        }
        channel.basicAck(tag,false);
    }
    @PreDestroy public void stop() { if (consumer != null) consumer.close(); }
}
