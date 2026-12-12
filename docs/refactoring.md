# Checkpoint 6 — approved refactoring evidence

This section preserves the Checkpoint 6 before/after evidence. The subsequent user-approved multiple-match duration estimate is a behavior change, not another refactoring; its code, additive result field and new tests are described in [architecture](architecture.md) and [testing](testing.md). The hashes below identify the Checkpoint 6 source and are not hashes of that later feature's working tree.

Both approved changes are implemented. Review baseline: `4769f18890ca8de58d8eda82f7ca3006b8e3b97e` (approved proposal documentation). Its application code matched the preserved `part2-initial` commit `5afeab0274e2cbad29c4d77e23a568dddd990749` before these edits. The after-state is now preserved in existing commit `42c6401347448deb16788fdecce0a20e83eee6e1`; Checkpoint 7 confirmed all three source hashes below match. No commit or tag was created by the assistant during either checkpoint. Regression results below were actually executed December 12, 2026 (America/Los_Angeles).

The original design already separated analysis through Command/Facade and centralized construction through Builder. These changes refine those responsibilities; they do not introduce those patterns after generation.

## R1 — separate execution/outcome mapping from delivery handling

**Before.** [AnalysisRequestConsumer](../src/main/java/com/setlistlab/worker/AnalysisRequestConsumer.java), at `part2-initial` lines 21–26 and 32–59, held SetlistAnalysisFacade and combined AMQP decoding, malformed-request handling, publication/acknowledgement, Command invocation and analysis exception mapping. The mapping block at initial lines 47–55 was:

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

**After.** New [AnalysisJobProcessor.process()](../src/main/java/com/setlistlab/worker/AnalysisJobProcessor.java) (line 15) holds the Facade, constructs/invokes AnalyzeSetlistCommand and returns the same Completed/Failed event values. It preserves both catch branches and safe error/partial-result mapping. It has no Channel, Delivery, codec, publisher or connection dependency. The consumer's constructor now takes the processor instead of the Facade; `handle()` retains this actual protocol sequence:

```java
publisher.publish(AnalysisEvent.started(request.reportId()));
AnalysisEvent terminal = processor.process(request);
publisher.publish(terminal);
channel.basicAck(tag,false);
```

The callback is now 20 lines rather than 28. More importantly, outcome mapping can be exercised directly without RabbitTemplate, Channel proxies or delivery serialization. AnalysisJobProcessorTest's three assertions-based scenarios first passed through the old consumer; afterward the same assertions target the processor and its AMQP scaffolding was removed. AnalyzeSetlistCommand.execute(), the Facade, publishers and malformed-message rules are unchanged. Publisher exceptions remain outside the analysis catches, so failed publication still stops the manual consumer without ack/reject of unconfirmed work.

**Benefit and cost.** Transport code no longer depends directly on Facade/AnalysisException or owns semantic outcome mapping. The tradeoff is one small concrete component and one delegation, with no new interface, factory, consumer hierarchy, pattern or dependency. There is no performance claim.

## R2 — clarify the existing centralized Builder validation

**Before.** [AnalysisReport.Builder.build()](../src/main/java/com/setlistlab/contracts/AnalysisReport.java), initial lines 60–109, combined entry coverage, checked accumulation, declared wire-total/completeness checks, report-type consistency and both cut/non-cut rule sets in 50 lines. AnalysisReport already had a private constructor and only one production construction call, inside build(). Facade and WireCodec already used that Builder.

**After.** build() remains the construction authority and is now 24 lines. Entry coverage, Math.addExact accumulation, declared-total/completeness checks and the partial-failure/outcome guard remain in their original order. The two existing branches were moved to private methods in the same Builder:

- `validateCutSuggestion(long total, boolean complete)` at line 85: complete/over-limit input, nonempty unique removals, unlocked/known IDs in original order, checked removal arithmetic and exact fitting retained runtime.
- `validateNonCutOutcome(long total, long lockedTotal, boolean complete)` at line 106: no suggestion fields for non-cut/failed outcomes; the existing Fits, Unresolved and strictly-exceeded locked-runtime predicates.

The final `new AnalysisReport(this, total, complete)` is still in build(), now line 82. No predicates, arithmetic, exception messages/order, product fields, public Builder methods or callers were changed. There is no ReportFactory or second validator.

**Benefit.** The construction method exposes the validation phases, while the two mutually exclusive rule sets have names and remain centralized inside Builder. This improves reviewability without claiming that construction was previously scattered. The Facade's incremental overflow guard and Strategy/wire checks remain separate because they protect different boundaries and safe partial-failure handling.

## Actual change references

Only three production files changed: the two existing files above and the new processor. These commands recover the immutable before-code and committed after-diff, including the new processor:

```powershell
git show part2-initial:src/main/java/com/setlistlab/worker/AnalysisRequestConsumer.java
git show part2-initial:src/main/java/com/setlistlab/contracts/AnalysisReport.java
git diff part2-initial 42c6401 -- src/main/java/com/setlistlab/worker/AnalysisRequestConsumer.java src/main/java/com/setlistlab/worker/AnalysisJobProcessor.java src/main/java/com/setlistlab/contracts/AnalysisReport.java
```

After-source Git blob hashes (content identifiers, not claimed commits):

| File | `git hash-object` result |
| --- | --- |
| AnalysisJobProcessor.java | `206a3bb297bd629766375f792e5c140c1e129aad` |
| AnalysisRequestConsumer.java | `7337279e213c5b3f9768d227e8bdb168b942b2d2` |
| AnalysisReport.java | `fdca5260ed4439240c5f0774e1301c337b6761fb` |

Tests changed only in AnalysisReportTest and AnalysisRequestConsumerTest, plus new AnalysisJobProcessorTest. State, Strategy, Facade, Adapter, Proxy, codecs, publishers, REST implementation, dependency/configuration files and frontend source are unchanged from `part2-initial`. In particular, no API or message field was added or removed.

## Actual regression results

Characterization was added and executed **before production edits**. The new processor-named test initially exercised the existing consumer mapping; after extraction only its invocation helper/imports changed. This distinguishes verified before/after behavior from historical Checkpoint 5 results.

```powershell
$env:MAVEN_USER_HOME = Join-Path (Get-Location) '.cache/maven-home'
.\mvnw.cmd '-Dmaven.repo.local=.cache/maven-repository' '-Dtest=AnalysisRequestConsumerTest,AnalysisJobProcessorTest,AnalysisReportTest,SetlistAnalysisFacadeTest,ReportStateTest,WireCodecTest,ExhaustiveCutSelectionStrategyTest' test -B -ntp
```

| Execution | Actual result |
| --- | --- |
| Focused suite before production edits | BUILD SUCCESS; 71 passed, 0 failures/errors/skips |
| Same focused suite after both refactorings | BUILD SUCCESS; 71 passed, 0 failures/errors/skips |
| Full Java 25 `clean verify -B -ntp` with the same cache flag | BUILD SUCCESS; 111 deterministic cases passed, 0 failures/errors; 3 opt-in cases skipped (114 total); both executable JARs packaged |
| Real RabbitMQ DistributedFlowTest after packaging | BUILD SUCCESS; 1 multi-scenario acceptance test passed in separate REST/worker JVMs |
| Class, Sequence and Component PlantUML sources | All passed syntax validation with installed PlantUML MIT 1.2026.8 |

Focused counts: Consumer 7, Processor 3, Builder 12, Facade 7, State 3, WireCodec 25, Strategy 14. Added cases protect unconfirmed Started (no analysis/ack), confirmed Failed before ack, recoverable/unrecoverable malformed requests, unconfirmed malformed-failure publication (no ack/reject), safe outcome/partial-data mapping, correctly calculated but over-budget retained runtime, prohibited non-cut suggestion fields, locked-runtime equality and checked overflow. Existing serialization/immutable-field, foreign/locked/repeated/unsorted ID, partial/outage and exact optimizer checks also passed.

For the broker run, local credentials came from ignored `.env`; the isolated virtual host was `setlistlab-refactor-tests`:

```powershell
$env:RABBITMQ_VHOST = 'setlistlab-refactor-tests'
$env:RUN_BROKER_TESTS = 'true'
.\mvnw.cmd '-Dmaven.repo.local=.cache/maven-repository' '-Dtest=DistributedFlowTest' test -B -ntp
```

The existing harness verified Queued with worker stopped → same report completes after startup; persistent JSON/correlation; the 15:10 → 12:20 fixture; partial/outage/infeasible/tie/empty results; REST validation; duplicate/unknown/malformed events; and report loss after REST restart. Deleting only its test result queue made terminal publication unroutable: the refactored worker stopped its consumer without acknowledging, leaving the request ready for explicit restart. The synthetic test catalog remains test-only; no new claim of live MusicBrainz verification is made. Harness JVMs were stopped, and the disposable test virtual host and broker were cleaned up afterward, preserving demo-root data.

Report serialization/validation and distributed results were unchanged, so a repeated browser/mobile or public-API run was unnecessary for these backend-only extractions. No UI source changed. The three skipped opt-in cases were DistributedFlowTest (run separately as above), MusicBrainzLiveTest and LiveDistributedFlowTest. Earlier live availability limitations remain recorded in [testing.md](testing.md); this refactoring did not modify API matching, rate limits, timeouts or retries.

## UML, pattern and stopping-point evidence

Class now assigns direct Command invocation to AnalysisJobProcessor; Sequence shows consumer → processor → Command → Facade, then a terminal event value back to the consumer; Component shows the processor within the same worker JVM. R2 changes private methods only, so no extra public Builder participant was added. Only those affected diagram portions and corresponding architecture/pattern descriptions were updated.

All seven patterns remain: Adapter and Proxy resolve/cache metadata; Processor invokes the existing Command; REST State owns lifecycle transitions; Strategy selects cuts; Builder remains the sole construction/validation authority; Facade coordinates analysis. The two independently runnable processes, two queues, correlation, ownership, statuses, input/JSON contracts and UI behavior are preserved.

Checkpoint 6 completed without assistant commit, push, final tag or video work. Checkpoint 7 subsequently verified the existing committed after-state and reused these regressions without changing application code. `part2-initial^{}` still resolves to `5afeab0274e2cbad29c4d77e23a568dddd990749`; the annotation object has its own different hash. `part2-final` remains absent by instruction. See the [final audit](PART2_PLAN.md#assignment-requirements-and-evidence) for submission status.
