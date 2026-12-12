package com.setlistlab.rest;

import com.setlistlab.contracts.SetlistSnapshot;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

@Repository
public class ReportRepository {
    private final ConcurrentHashMap<UUID,ReportContext> reports = new ConcurrentHashMap<>();
    public ReportContext create(SetlistSnapshot snapshot) {
        var context = new ReportContext(UUID.randomUUID(),snapshot);
        reports.put(context.reportId(),context);
        return context;
    }
    public Optional<ReportContext> find(UUID id) { return Optional.ofNullable(reports.get(id)); }
}
