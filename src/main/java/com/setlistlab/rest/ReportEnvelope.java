package com.setlistlab.rest;

import com.setlistlab.contracts.*;
import java.util.UUID;

public record ReportEnvelope(UUID reportId, SetlistSnapshot snapshot, ReportStatus status,
                             AnalysisReport result, ReportError error) { }
