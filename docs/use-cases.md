# Written use cases

These flows implement [requirements](requirements.md); wire contracts are canonical in [architecture](architecture.md). The primary actor is the performer. MusicBrainz and RabbitMQ are supporting systems.

## UC-01 — Prepare a setlist (FR-01)

Precondition: the main screen is open. The performer enters a name and time limit, fills 3–5 title/artist rows, optionally locks rows, and changes their order with up/down controls. Add assigns a new ID; reorder and edits preserve IDs. Remove deletes only the selected row. The draft is ready to submit when valid.

Alternatives: incomplete inputs remain editable with field errors; a sixth row cannot be added. Rows may be removed below three, but Analyze then remains disabled. Every content, lock, count, or order change increments the draft revision and invalidates Apply on an existing report.

## UC-02 — Analyze a snapshot (FR-02–07, FR-09)

Precondition: a valid draft. The performer selects Analyze. The browser captures the draft/revision; REST validates, creates a Queued report and publishes its snapshot. After broker confirmation the browser selects the returned ID and polls. The worker publishes Started, resolves each entry, computes runtime and optional cuts, and publishes a terminal event. REST records the result and the browser shows Completed or Failed.

Alternatives:

- Invalid input: REST returns 400; the browser retains the draft and shows errors.
- Worker stopped: the report stays Queued without a queue-wait timeout, then proceeds when the worker starts.
- Broker acceptance unavailable/uncertain: show the 503 explanation; do not automatically resubmit. Explicit resubmission may duplicate work after an uncertain confirmation.
- Multiple exact recordings whose valid lengths differ by at most 2000ms: use the longest under architecture's matching rule, display the duration normally and continue analysis. Transient lookup failures get the bounded retries defined in architecture while the report remains Processing. Wider ambiguity/missing/unavailable duration after attempts: show per-entry reasons and partial runtime, without cuts. If no lookup can complete because of an operational outage, show Failed with any partial information.
- Complete runtime fits: show remaining time or exact fit, with no cuts. Otherwise show suggested cuts or explain why locks make fitting impossible.
- The performer edits while waiting: analysis continues for its captured snapshot; Apply remains disabled. A new Analyze selects a new report; stale submission/poll responses cannot take over the panel.

Postcondition: the draft is unchanged by analysis. A terminal report is immutable.

## UC-03 — Apply suggested cuts (FR-08)

Precondition: selected report is Completed/CUTS_SUGGESTED, belongs to the unchanged draft revision captured at submission, and has not been applied. The performer selects Apply. The browser removes exactly the suggested entry IDs, preserves all remaining order and locks, advances the revision, and disables Apply for that report.

Alternatives: if the draft changed, a newer report was selected, or the result contains no applicable cuts, Apply is disabled with an explanation. If applying leaves fewer than three entries (possibly none), show that the next analysis requires 3–5 entries. Nothing is removed before Apply.

## UC-04 — Correct or resubmit (FR-04, FR-09)

Precondition: an unresolved, failed, or otherwise reviewed report is displayed. The performer edits title/artist or other draft fields, or waits for an operational issue to clear, then uses Analyze again. REST creates a new report ID; the prior report is not retried or overwritten. No candidate picker, recording-ID field, or duration override is offered.
