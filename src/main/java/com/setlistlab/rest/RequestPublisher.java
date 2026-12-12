package com.setlistlab.rest;

import com.setlistlab.contracts.AnalysisRequested;
import com.setlistlab.messaging.*;
import org.springframework.stereotype.Component;

@Component
public class RequestPublisher {
    private final ConfirmedMessagePublisher publisher;
    private final WireCodec codec;
    public RequestPublisher(ConfirmedMessagePublisher publisher, WireCodec codec) { this.publisher = publisher; this.codec = codec; }
    public void publish(AnalysisRequested request) { publisher.publish("analysis.requests",request.reportId(),codec.writeRequest(request)); }
}
