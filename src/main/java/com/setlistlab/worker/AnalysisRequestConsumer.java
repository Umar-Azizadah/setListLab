package com.setlistlab.worker;

import com.rabbitmq.client.*;
import com.setlistlab.analysis.*;
import com.setlistlab.contracts.*;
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
public class AnalysisRequestConsumer {
    private static final Logger log = LoggerFactory.getLogger(AnalysisRequestConsumer.class);
    private final RabbitProperties properties;
    private final SetlistAnalysisFacade facade;
    private final EventPublisher publisher;
    private final WireCodec codec;
    private ManualMessageConsumer consumer;
    public AnalysisRequestConsumer(RabbitProperties properties, SetlistAnalysisFacade facade, EventPublisher publisher, WireCodec codec) {
        this.properties = properties; this.facade = facade; this.publisher = publisher; this.codec = codec;
    }
    @EventListener(ApplicationReadyEvent.class)
    public void start() throws IOException, TimeoutException {
        consumer = new ManualMessageConsumer(properties,"analysis.requests",this::handle);
    }
    void handle(Channel channel, Delivery delivery) throws IOException {
        long tag = delivery.getEnvelope().getDeliveryTag();
        AnalysisRequested request;
        try {
            var body = codec.readBody(delivery.getBody());
            codec.correlatedId(body,delivery.getProperties().getCorrelationId(),delivery.getProperties().getContentType());
            request = codec.readRequest(body);
        } catch (IllegalArgumentException invalid) {
            var id = codec.recoverId(delivery.getBody(),delivery.getProperties().getCorrelationId());
            if (id.isPresent()) publisher.publish(AnalysisEvent.failed(id.get(),ReportError.of("INVALID_MESSAGE"),null));
            channel.basicReject(tag,false);
            log.warn("Rejected malformed analysis request");
            return;
        }
        publisher.publish(AnalysisEvent.started(request.reportId()));
        AnalysisEvent terminal;
        try {
            var result = new AnalyzeSetlistCommand(request,facade).execute();
            terminal = AnalysisEvent.completed(request.reportId(),result);
        } catch (AnalysisException failure) {
            terminal = AnalysisEvent.failed(request.reportId(),ReportError.of(failure.code()),failure.partialResult());
        } catch (RuntimeException failure) {
            terminal = AnalysisEvent.failed(request.reportId(),ReportError.of("ANALYSIS_ERROR"),null);
        }
        publisher.publish(terminal);
        channel.basicAck(tag,false);
        log.info("Confirmed {} and acknowledged request {}",terminal.messageType(),request.reportId());
    }
    @PreDestroy public void stop() { if (consumer != null) consumer.close(); }
}
