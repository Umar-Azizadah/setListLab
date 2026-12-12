# Main-screen UI specification

Behavior follows [requirements](requirements.md) and [contracts](architecture.md). One screen, plain HTML/CSS/JavaScript served at `/`; no frontend build or framework.

## Layout and style

Use a minimal dark music-inspired workspace: near-black background `#101210`, charcoal panels `#1A1E1A`, near-white text `#F1F5EF`, muted text `#ADB8AA`, subtle borders `#354132`, and lime accent `#C5F36B`. Use system sans-serif typography, tabular numerals for durations, generous spacing, modest corner radii, and no decorative artwork or animation dependency. Lime highlights Analyze, focus and selected state; status also has explicit text.

At desktop width, center a roughly 1200px workspace beneath a compact “Setlist Lab” heading and recorded-runtime caveat. Use a two-column grid, editor left and report right, with equal flexible columns and a 24px gap. Below 800px stack editor above report without horizontal scrolling. Maintain visible keyboard focus, associated labels, accessible contrast, real buttons, and a polite live region for status changes; do not announce every unchanged poll.

## Editor, left column

- Labeled name field and time-limit fields: whole minutes (0–1440) and seconds (0–59). Convert to milliseconds and enforce the canonical positive/24-hour bound. This minute/second input is a subset of the REST millisecond contract.
- Initially three blank rows. Each row shows position, title, artist, labeled Locked checkbox, Up, Down and Remove buttons. Accessible control names include row position; disable Up/Down at boundaries. IDs stay hidden and stable.
- Add track is disabled at five rows; Remove may leave fewer than three. Show “3–5 tracks required to analyze” when needed. Locks affect cut selection, not manual editing/removal.
- Analyze is enabled only for valid inputs and while no POST is pending. Show inline validation and retain the draft after errors. Editing remains available while a report is Queued/Processing; another Analyze is allowed after POST completes.

## Report, right column

| State | Display |
| --- | --- |
| Before submission | Brief empty-state explanation and recorded-runtime caveat |
| POST pending | “Submitting…”; prevent duplicate click; retain any prior result marked as previous |
| Queued | Report name/ID and “Queued — waiting for the worker”; no artificial timeout |
| Processing | “Processing — resolving recorded durations”; no invented percentage |
| Completed | Snapshot name/time limit, ordered title/artist/lock rows, duration or unresolved reason, and outcome-specific summary |
| Failed | Safe explanation, any partial runtime/resolutions, and instruction to Analyze again as a new report |

Format positive milliseconds as `m:ss` by flooring to whole seconds for display, using total minutes (no 60-minute wrap). Calculations always retain milliseconds. Show “less than 0:01” for a positive remaining/exceeded amount below one second; avoid claiming exact fit from rounded numbers.

Display resolved rows normally, including those with `multipleMatchEstimate=true`; do not show a per-track multiple-recording explanation. The flag remains result metadata. Such rows participate in runtime/cuts normally. Overall runtime remains labeled estimated. Processing may last longer during the bounded MusicBrainz retries.

For FITS show complete estimated runtime and remaining time, or “Exact fit” only on millisecond equality. For CUTS_SUGGESTED show original complete runtime, exceeded time, highlighted proposed removal rows, resulting runtime, and Apply suggestions. For NO_VALID_SOLUTION explain that locked tracks alone exceed the limit. For UNRESOLVED_TRACKS show “Known runtime (partial)”, reasons beside unresolved entries, and guidance to edit title/artist and analyze again; omit remaining/exceeded calculations and cuts. Never display unknown durations as `0:00`. If every entry would be cut, explicitly say “These cuts leave an empty setlist.”

## Revision, selection and errors

Each Analyze captures an immutable draft copy, revision and new monotonically increasing submission token. Select its returned report only if that token is still current. Poll only the selected ID, about once per second with at most one poll in flight; stop on a terminal result. Discard responses whose ID/token is no longer current, including late responses from older POSTs/polls. Editing does not mutate the snapshot shown in the report.

Enable Apply only for the selected Completed/CUTS_SUGGESTED result, matching captured revision, matching entry IDs and unapplied result. Every editor change increments revision even if later undone. After an edit, show “Draft changed — analyze again to apply suggestions.” Applying removes precisely the proposed IDs, preserves remaining order, increments revision and disables Apply. Below three retained entries, explain the next submission requirement.

POST 400 shows field errors; 503 explains unavailable or uncertain broker acceptance and requires explicit Analyze to resubmit. Poll network/503 failures show “Report temporarily unavailable” and allow ongoing read-only polling; 404 stops polling and explains that reports may be lost after REST restart. Keep current content visible on transient fetch errors. No automatic resubmission, candidate picker, manual duration field, report-history screen, or persistence controls.
