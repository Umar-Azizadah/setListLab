package com.setlistlab.worker;

import com.setlistlab.contracts.AnalysisEvent;
import com.setlistlab.messaging.*;
import org.springframework.stereotype.Component;

@Component
public class EventPublisher {
    private final ConfirmedMessagePublisher publisher;
    private final WireCodec codec;
    public EventPublisher(ConfirmedMessagePublisher publisher, WireCodec codec) { this.publisher = publisher; this.codec = codec; }
    public void publish(AnalysisEvent event) { publisher.publish("analysis.events",event.reportId(),codec.writeEvent(event)); }
}
