package com.setlistlab.rest;

import com.fasterxml.jackson.databind.node.TextNode;
import com.setlistlab.contracts.AnalysisRequested;
import com.setlistlab.messaging.*;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class AnalysisController {
    private final ReportRepository repository;
    private final RequestPublisher publisher;
    private final WireCodec codec;
    public AnalysisController(ReportRepository repository, RequestPublisher publisher, WireCodec codec) {
        this.repository = repository; this.publisher = publisher; this.codec = codec;
    }
    @PostMapping(value="/api/analyses",consumes="application/json")
    public ResponseEntity<?> submit(@RequestBody byte[] body) {
        var snapshot = codec.readSnapshot(codec.readBody(body));
        var context = repository.create(snapshot);
        try { publisher.publish(new AnalysisRequested(context.reportId(),snapshot)); }
        catch (PublisherFailure failure) {
            context.onFailed(failure.error(),null);
            return ResponseEntity.status(503).body(new ApiError(failure.error().code(),failure.error().message(),
                    List.of(),context.reportId(),failure.acceptanceUncertain()));
        }
        return ResponseEntity.accepted().location(URI.create("/api/reports/" + context.reportId()))
                .body(Map.of("reportId",context.reportId()));
    }
    @GetMapping("/api/reports/{reportId}")
    public ResponseEntity<?> getReport(@PathVariable String reportId) {
        var id = WireCodec.uuid(TextNode.valueOf(reportId),"reportId");
        var report = repository.find(id);
        if (report.isEmpty()) return ResponseEntity.status(404).body(new ApiError("REPORT_NOT_FOUND",
                "Report not found. Reports are lost when the REST service restarts.",List.of(),null,null));
        return ResponseEntity.ok(report.get().view());
    }
}
