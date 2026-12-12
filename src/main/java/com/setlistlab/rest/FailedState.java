package com.setlistlab.rest;

/** Terminal state deliberately ignores all later events. */
public final class FailedState implements ReportState {
    public ReportStatus status() { return ReportStatus.FAILED; }
}
