package com.setlistlab.messaging;

import com.setlistlab.contracts.ReportError;

public final class PublisherFailure extends RuntimeException {
    private final boolean uncertain;
    public PublisherFailure(boolean uncertain, Throwable cause) {
        super("Broker acceptance could not be established.",cause);
        this.uncertain = uncertain;
    }
    public boolean acceptanceUncertain() { return uncertain; }
    public ReportError error() { return ReportError.of(uncertain ? "BROKER_ACCEPTANCE_UNCERTAIN" : "BROKER_UNAVAILABLE"); }
}
