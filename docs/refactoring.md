## Findings and recommended scope

| Submitted objective                           | Existing implementation                                                                                                                                                                            | Remaining opportunity                                                                                                                                                                  |
| --------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Separate message handling and analysis        | Consumer already delegates calculations through Command → Facade → catalog/Strategy/Builder. Connection management and confirmed publishing are already separate.                                  | R1: isolate the worker's terminal-outcome/error mapping from AMQP delivery handling. No algorithms need moving out of the consumer.                                                    |
| Centralize report construction and validation | Already achieved structurally: AnalysisReport has a private constructor, with one constructor call inside Builder.build(). Facade completion/failure paths and wire decoding all use that Builder. | R2: improve the cohesion of the existing central validator by extracting its cut and non-cut validation branches into private methods. Do not introduce a second factory or validator. |

Recommend only R1 and R2, individually approvable. The initial design is already substantially separated; neither proposal should be described as introducing Command, Facade or Builder after generation.

## R1 — separate execution/outcome mapping from delivery handling

**Actual code.** [AnalysisRequestConsumer](../src/main/java/com/setlistlab/worker/AnalysisRequestConsumer.java), baseline lines 21–26 and `handle()` lines 32–59, depends directly on SetlistAnalysisFacade. Its delivery callback validates JSON/correlation, handles malformed requests, publishes Started, constructs/invokes the Command, translates analysis exceptions into terminal events, publishes the result, and acknowledges delivery. The remaining execution/mapping block is lines 47–55:

```java
AnalysisEvent terminal;
try {
    var result = new AnalyzeSetlistCommand(request,facade).execute();
    terminal = AnalysisEvent.completed(request.reportId(),result);
} catch (AnalysisException failure) {
    terminal = AnalysisEvent.failed(request.reportId(),ReportError.of(failure.code()),failure.partialResult());
} catch (RuntimeException failure) {
    terminal = AnalysisEvent.failed(request.reportId(),ReportError.of("ANALYSIS_ERROR"),null);
}
```

This is a modest responsibility/coupling issue, not a large-method crisis: the entire callback is 28 lines. Its analysis exception vocabulary and Command creation are nevertheless interleaved with broker operations, and its constructor requires the Facade even when testing only delivery behavior.

**Proposed change.** Extract that block into one concrete worker-side `AnalysisJobProcessor.process(AnalysisRequested)` method returning a Completed or Failed AnalysisEvent. The processor holds the Facade, constructs/invokes AnalyzeSetlistCommand, and preserves the current exception-to-event mapping. It has no Channel, Delivery, WireCodec, publisher, acknowledgement, or connection dependency. It returns an event value; it never sends one.

AnalysisRequestConsumer then depends on the processor rather than directly on the Facade/AnalysisException. It retains this explicit protocol order: decode/validate → publish and confirm Started → process request → publish and confirm terminal event → ack. Keep malformed-message recovery/rejection in the consumer. Keep publisher exceptions outside the processor's analysis catch blocks so broker failure still stops the manual consumer without acknowledging work.

**Affected code.** Add `worker/AnalysisJobProcessor.java`; update AnalysisRequestConsumer's constructor/field and `handle()` delegation; update AnalysisRequestConsumerTest and add focused AnalysisJobProcessorTest cases. The existing worker package scan can discover a concrete component; no new interface, command factory, abstract consumer hierarchy or dependency is warranted. AnalyzeSetlistCommand.execute(), SetlistAnalysisFacade and EventPublisher behavior remain unchanged.

**Benefit and tradeoff.** Analysis outcome/error mapping becomes testable without AMQP objects, and delivery tests can concentrate on validation, publication and acknowledgement. Changes to semantic failure mapping no longer require editing the transport callback. Cost: one small class and one delegation. There is no claimed algorithmic or performance improvement, and the processor still intentionally uses the existing request/event value contracts. Do not extract more layers from this nine-line block.

**Required regressions.** Preserve the existing consumer success-order and unconfirmed-terminal tests. Add outcome-mapping cases for successful reports, LOOKUP_OUTAGE with its partial result, and unexpected analysis failure with safe ANALYSIS_ERROR information. Verify the report ID and partial object survive mapping and no diagnostic cause is serialized. Add focused consumer cases for unconfirmed Started, confirmed Failed before ack, and malformed requests with/without a recoverable ID; failure publication must confirm before reject, and unconfirmed failure publication must neither ack nor reject before the connection is stopped. Rerun the actual broker test's stopped-worker and unroutable-terminal scenarios.

**Specification impact if approved.** Command remains the concrete command and Facade remains its receiver; the new processor becomes the direct invoker. Update that participant/edge in Class and Sequence diagrams and the Component diagram's current “Request consumer / Command invoker” label as needed. Update the corresponding architecture/pattern descriptions only. Process boundaries, ownership, message contracts and acceptance behavior remain unchanged. No diagrams are changed by this review.

## R2 — clarify the existing centralized Builder validation

**Actual code.** [AnalysisReport.Builder.build()](../src/main/java/com/setlistlab/contracts/AnalysisReport.java), baseline lines 60–109, combines five concerns in 50 lines: ordered entry coverage, checked runtime/locked-runtime accumulation, declared wire-total/completeness checks, report-type/outcome consistency, and cut/non-cut validation. The cut branch at lines 78–95 checks completeness, duplicates, locks, removal identity/order and retained runtime; the non-cut branch at lines 97–106 rejects suggestions and checks Fits/Unresolved/Infeasible outcomes.

The private AnalysisReport constructor is at line 21; its only production call is line 108. [SetlistAnalysisFacade.analyze()/partial()](../src/main/java/com/setlistlab/analysis/SetlistAnalysisFacade.java) use the Builder at lines 37–43 and 58, and [WireCodec.readReport()](../src/main/java/com/setlistlab/messaging/WireCodec.java) reconstructs incoming results through it. There is no remaining scattered construction path to centralize. The closest worthwhile improvement is making this existing central authority easier to inspect and change safely.

**Proposed change.** Extract two private Builder methods, with names such as `validateCutSuggestion(long total, boolean complete)` and `validateNonCutOutcome(long total, long lockedTotal, boolean complete)`. Keep entry coverage/accumulation, declared-total/completeness checks and the partial-failure/outcome guard in build(), before delegation. Keep the final private-constructor call in build(). Move the existing branches without changing their predicates, checked arithmetic, order of checks or exception behavior.

**Affected code.** AnalysisReport.Builder.build() and two private helpers in the same file; focused additions to AnalysisReportTest if needed. No public Builder signature, product field, JSON contract or caller changes are required. No new ReportFactory, validator service, shared mutable accumulator or additional design pattern is proposed.

**Benefit.** build() reads as ordered construction/validation phases, while the two mutually exclusive rule sets have explicit names and stay in the Builder. This improves reviewability of outcome-specific rules without duplicating or weakening validation. The improvement is cohesion/readability, not a claim that centralized construction was previously missing. Private helper extraction alone does not require regenerating the UML.

**Required regressions.** Retain all current AnalysisReportTest cases: immutable/serialized fields, missing/misordered/repeated entries, wrong totals/completeness, locked/foreign/repeated/unsorted removals, unresolved cuts, false outcomes and failure-partial rules. Add targeted characterization where current coverage is indirect: mathematically consistent retained runtime that still exceeds the limit; no suggestion fields for non-cut/failed outcomes; strict locked-runtime equality versus infeasibility; checked-sum overflow. Rerun WireCodecTest to prove incoming totals are still revalidated and the serialized product is unchanged. Retain Facade outage/partial/overflow and exact Strategy regressions.

## Checks that should remain separate

- Do not “move analysis out of the consumer” by reintroducing work already done: lookup, runtime selection and cut optimization already belong to the Adapter/Proxy, Facade and Strategy. REST's ReportEventConsumer applies report lifecycle events; it must not acquire worker analysis responsibilities.
- Do not merge the two consumers into a generic superclass. ManualMessageConsumer already centralizes connection/prefetch/stop behavior, while the consumers have different rejection, publication and data-ownership obligations.
- WireCodec's JSON shape/token/correlation checks and its Builder revalidation serve different purposes. Keep strict wire checks and never deserialize reports through a path that bypasses the Builder.
- The Facade's `knownTotal = Math.addExact(...)` looks like repeated arithmetic, but it detects overflow **before** appending an unsafe resolution, allowing the existing failure path to preserve safe partial data. Removing it as “duplicate Builder validation” could cause partial-report construction to overflow too. Keep this guard and its existing regression.
- Strategy input checks and Builder checks also serve different boundaries: the former protects optimization; the latter validates final products, including received messages. Do not combine them in this small refactoring. Similar CatalogResolution/TrackResolution field checks are not evidence that full reports are built in multiple places.

## Regression and evidence workflow after approval

Before changing code, add the targeted characterization cases needed for the approved proposal and run them against the initial behavior. Existing historical results are in [testing.md](testing.md); **no builds, tests or live API calls were run for this documentation-only review**.

| Proposal                  | Focused suite after its changes                                                                                                                   |
| ------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| R1                        | AnalysisJobProcessorTest (new), AnalysisRequestConsumerTest; retain SetlistAnalysisFacadeTest and ReportStateTest                                 |
| R2                        | AnalysisReportTest, WireCodecTest, SetlistAnalysisFacadeTest, ExhaustiveCutSelectionStrategyTest                                                  |
| Approved changes together | Maven `clean verify`, then opt-in DistributedFlowTest using the isolated-broker setup in [README](../README.md#real-distributed-acceptance-tests) |

Use terminal Maven commands. Validate broker confirmation/acknowledgement ordering with the existing real two-JVM harness, including stopped-worker processing, malformed/duplicate events and the unroutable result queue. No frontend changes are proposed; compare report JSON and perform a brief Analyze/Apply/partial-report smoke check if integration output changes. Do not repeat a full responsive/accessibility review for unchanged UI. MusicBrainz itself is unchanged; a fresh public API run is not required to establish these internal refactorings, and any later live outage must be recorded honestly.

Preserve Adapter, Proxy, Command, State, Strategy, Builder and Facade; retain the two JVMs, two queues, report correlation/ownership, statuses, cache policy, API matching/timeouts/rate limiting and UI behavior. Preserve `part2-initial` unchanged. Approval of these proposals would authorize their implementation scope, not unrelated redesign or automatic `part2-final` creation.

Append actual changed commit references/diffs, the specific design benefit and real regression commands/results here.
