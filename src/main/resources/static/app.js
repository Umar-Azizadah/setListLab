import {newEntry,formatDuration,formatBudget,validateDraft,snapshotOf,canApply,removeSuggestions} from './editor-model.js';

const $ = id => document.getElementById(id);
const draft = {name:'',minutes:'13',seconds:'0',entries:[newEntry(),newEntry(),newEntry()]};
let revision = 0, token = 0, pending = false, displayed = null, selectedId = null;
let pollTimer = null, polling = false, pollStopped = false;
const reasons = {NO_MATCH:'No exact match. Edit title or artist and analyze again.',AMBIGUOUS:'Multiple recordings match. Edit title or artist and analyze again.',
  INCOMPLETE_SEARCH:'Search results are incomplete. Refine title or artist.',MISSING_DURATION:'Recording duration is unavailable.',LOOKUP_UNAVAILABLE:'Metadata lookup unavailable. Analyze again later.'};
const element = (tag,text,className) => {
  const node = document.createElement(tag); if (text !== undefined) node.textContent = text; if (className) node.className = className; return node;
};
function setStatus(text,badge) {
  if ($('status').textContent !== text) $('status').textContent = text;
  $('status-badge').textContent = badge;
  $('status-badge').classList.toggle('active',['Queued','Processing','Completed'].includes(badge));
}
function notice(id,text) { $(id).textContent = text; $(id).hidden = !text; }
function changeDraft() { revision++; validate(); renderApply(); }

function renderEditor() {
  $('tracks').replaceChildren();
  draft.entries.forEach((entry,index) => {
    const row = element('div',undefined,'track'); row.dataset.entryId = entry.entryId;
    const top = element('div',undefined,'track-top'); top.append(element('span',`TRACK ${String(index+1).padStart(2,'0')}`,'track-number'));
    const lockLabel = element('label','', 'track-lock');
    const lock = document.createElement('input'); lock.type = 'checkbox'; lock.checked = entry.locked; lock.dataset.field = 'locked';
    lock.setAttribute('aria-label',`Locked, track ${index+1}`); lockLabel.append(lock,document.createTextNode('Locked')); top.append(lockLabel);
    const fields = element('div',undefined,'track-fields');
    for (const field of ['title','artist']) {
      const wrap = element('div'); const inputId = `${field}-${entry.entryId}`;
      const label = element('label',field === 'title' ? 'Song title' : 'Artist'); label.htmlFor = inputId;
      const input = document.createElement('input'); input.id = inputId; input.value = entry[field]; input.dataset.field = field;
      input.maxLength = 400; input.placeholder = field === 'title' ? 'Song title' : 'Artist name';
      input.setAttribute('aria-label',`${field === 'title' ? 'Song title' : 'Artist'}, track ${index+1}`);
      const error = element('p',undefined,'field-error'); error.id = `${inputId}-error`; error.dataset.errorPath = `entries[${index}].${field}`;
      input.setAttribute('aria-describedby',error.id); wrap.append(label,input,error); fields.append(wrap);
    }
    const controls = element('div',undefined,'track-controls');
    for (const [action,label] of [['up','↑ Up'],['down','↓ Down'],['remove','Remove']]) {
      const button = element('button',label,action === 'remove' ? 'small-button remove' : 'small-button');
      button.type = 'button'; button.dataset.action = action; button.setAttribute('aria-label',`${action === 'up' ? 'Move up' : action === 'down' ? 'Move down' : 'Remove'}, track ${index+1}`);
      button.disabled = (action === 'up' && index === 0) || (action === 'down' && index === draft.entries.length-1); controls.append(button);
    }
    row.append(top,fields,controls); $('tracks').append(row);
  });
  validate();
}
function validate() {
  const errors = validateDraft(draft);
  $('name-error').textContent = errors.name || '';
  $('setlist-name').setAttribute('aria-invalid',String(!!errors.name));
  $('time-error').textContent = errors.time || '';
  for (const id of ['minutes','seconds']) $(id).setAttribute('aria-invalid',String(!!errors.time));
  document.querySelectorAll('[data-error-path]').forEach(node => {
    node.textContent = errors[node.dataset.errorPath] || '';
    node.previousElementSibling.setAttribute('aria-invalid',String(!!node.textContent));
  });
  $('track-count').textContent = `${draft.entries.length} / 5 tracks`;
  $('count-hint').textContent = errors.entries || '';
  $('add-track').disabled = draft.entries.length >= 5;
  $('analyze').disabled = pending || Object.keys(errors).length > 0;
  $('analyze').textContent = pending ? 'Submitting…' : 'Analyze setlist ↗';
  $('validation-summary').textContent = Object.keys(errors).length ? 'Complete the fields above to analyze your set.' : 'Ready when you are.';
}
function renderApply() {
  const suggestions = displayed?.report.result?.outcome === 'CUTS_SUGGESTED';
  $('apply').hidden = !suggestions;
  $('apply').disabled = !canApply(displayed,draft,revision,token,pending) || (pollStopped && displayed.report.status !== 'COMPLETED');
  $('apply-note').textContent = !suggestions ? '' : displayed.applied ? 'Suggestions applied. Analyze again after editing your set.' :
    displayed.revision !== revision ? 'Draft changed — analyze again to apply suggestions.' :
    displayed.token !== token || pending ? 'A new analysis was submitted. This is a previous report.' : '';
}
function renderReport() {
  if (!displayed) { renderApply(); return; }
  const report = displayed.report;
  const content = $('report-content'); content.replaceChildren();
  content.append(element('h3',report.snapshot.name,'report-title'),element('p',`Limit ${formatDuration(report.snapshot.timeLimitMs)} · Report ${report.reportId}`,'report-meta'));
  const labels = {QUEUED:['Queued — waiting for the worker','Queued'],PROCESSING:['Processing — resolving recorded durations','Processing'],COMPLETED:['Analysis complete','Completed'],FAILED:['Analysis failed — submit a new report to try again','Failed']};
  if (!pending) setStatus(...labels[report.status]);
  if (report.error) content.append(element('p',report.error.message,'notice error'));
  const result = report.result;
  if (result) {
    content.append(element('p',result.runtimeComplete ? 'Estimated runtime' : 'Known runtime (partial)','runtime-label'),element('p',formatDuration(result.knownRuntimeMs),'runtime'));
    const list = element('ol',undefined,'report-tracks');
    report.snapshot.entries.forEach((entry,index) => {
      const resolution = result.entries[index];
      const cut = result.removalEntryIds.includes(entry.entryId);
      const row = element('li',undefined,cut ? 'report-track cut' : 'report-track'); row.dataset.entryId = entry.entryId;
      const detail = element('div'); detail.append(element('span',`${index+1}. ${entry.title}${entry.locked ? ' · Locked' : ''}${cut ? ' · Suggested cut' : ''}`,'title'),element('span',entry.artist,'artist'));
      if (resolution.status === 'UNRESOLVED') detail.append(element('span',reasons[resolution.reason] || 'Duration unresolved.','reason'));
      row.append(detail,element('span',resolution.status === 'RESOLVED' ? formatDuration(resolution.durationMs) : 'Unresolved','duration')); list.append(row);
    });
    content.append(list);
    if (result.runtimeComplete) {
      const delta = report.snapshot.timeLimitMs-result.knownRuntimeMs;
      content.append(element('p',delta === 0 ? 'Exact fit.' : delta > 0 ? `${formatBudget(delta)} remaining.` : `${formatBudget(-delta)} over the limit.`,'result-summary'));
    }
    if (result.outcome === 'CUTS_SUGGESTED') {
      const summary = element('p',`Remove ${result.removalEntryIds.length} unlocked track${result.removalEntryIds.length === 1 ? '' : 's'} to fit. `,'result-summary');
      summary.append(element('strong',`New runtime ${formatDuration(result.resultingRuntimeMs)}. `),document.createTextNode(`${formatBudget(report.snapshot.timeLimitMs-result.resultingRuntimeMs)} remaining.`));
      content.append(summary);
      if (result.removalEntryIds.length === report.snapshot.entries.length) content.append(element('p','These cuts leave an empty setlist.','notice'));
    } else if (result.outcome === 'NO_VALID_SOLUTION') content.append(element('p','No valid solution: locked tracks alone exceed the time limit. Unlock a track or increase the limit.','notice'));
    else if (result.outcome === 'UNRESOLVED_TRACKS') content.append(element('p','Durations are unresolved, so no cuts can be suggested. Edit title or artist and analyze again.','notice'));
  }
  renderApply();
}
function schedulePoll(currentToken,id) {
  clearTimeout(pollTimer); pollTimer = setTimeout(() => poll(currentToken,id),1000);
}
async function poll(currentToken,id) {
  if (currentToken !== token || id !== selectedId || pollStopped) return;
  if (polling) { schedulePoll(currentToken,id); return; }
  polling = true;
  try {
    const response = await fetch(`/api/reports/${id}`,{cache:'no-store'});
    if (currentToken !== token || id !== selectedId) return;
    if (response.status === 404) { pollStopped = true; notice('poll-note','Report not found. Reports may be lost after a REST restart. Analyze again.'); renderApply(); return; }
    if (!response.ok) throw new Error('Report unavailable');
    const report = await response.json();
    if (currentToken !== token || id !== selectedId) return;
    displayed.report = report; notice('poll-note',''); renderReport();
    if (['COMPLETED','FAILED'].includes(report.status)) pollStopped = true;
  } catch (error) {
    if (currentToken === token && id === selectedId) notice('poll-note','Report temporarily unavailable. Read-only status polling will continue.');
  } finally {
    polling = false;
    if (currentToken === token && id === selectedId && !pollStopped) schedulePoll(currentToken,id);
  }
}
$('editor').addEventListener('input',event => {
  const input = event.target;
  if (input.id === 'setlist-name') draft.name = input.value;
  else if (['minutes','seconds'].includes(input.id)) draft[input.id] = input.value;
  else if (input.dataset.field) {
    const entry = draft.entries.find(e => e.entryId === input.closest('.track').dataset.entryId);
    entry[input.dataset.field] = input.type === 'checkbox' ? input.checked : input.value;
  } else return;
  changeDraft();
});
$('tracks').addEventListener('click',event => {
  const button = event.target.closest('[data-action]'); if (!button) return;
  const index = draft.entries.findIndex(e => e.entryId === button.closest('.track').dataset.entryId);
  const action = button.dataset.action;
  if (action === 'remove') draft.entries.splice(index,1);
  else { const other = action === 'up' ? index-1 : index+1; [draft.entries[index],draft.entries[other]] = [draft.entries[other],draft.entries[index]]; }
  changeDraft(); renderEditor();
  const next = $('tracks').querySelectorAll('.track')[Math.min(index,draft.entries.length-1)];
  (next?.querySelector(`[data-action="${action}"]:not(:disabled)`) || $('add-track')).focus();
});
$('add-track').addEventListener('click',() => { if (draft.entries.length >= 5) return; draft.entries.push(newEntry()); changeDraft(); renderEditor(); $('tracks').lastElementChild.querySelector('[data-field="title"]').focus(); });
$('editor').addEventListener('submit',async event => {
  event.preventDefault(); if (pending || Object.keys(validateDraft(draft)).length) return;
  const snapshot = snapshotOf(draft), capturedRevision = revision, currentToken = ++token;
  clearTimeout(pollTimer); selectedId = null; pollStopped = false; pending = true;
  notice('request-error',''); notice('poll-note',''); validate(); renderApply();
  setStatus(displayed ? 'Submitting… Previous report shown below.' : 'Submitting…','Submitting');
  try {
    const response = await fetch('/api/analyses',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(snapshot)});
    const body = await response.json();
    if (currentToken !== token) return;
    if (!response.ok) {
      const fields = (body.fieldErrors || []).map(e => `${e.field}: ${e.message}`).join(' ');
      notice('request-error',`${body.message || 'Submission failed.'} ${fields}${body.reportId ? ` Report ${body.reportId}.` : ''}`);
      setStatus('Submission was not accepted. Review the error and analyze again.','Not accepted'); return;
    }
    selectedId = body.reportId;
    displayed = {revision:capturedRevision,token:currentToken,applied:false,
      report:{reportId:selectedId,snapshot,status:'QUEUED',result:null,error:null}};
    renderReport();
  } catch (error) {
    if (currentToken === token) { notice('request-error','Submission could not be confirmed. Explicit resubmission may duplicate work.'); setStatus('Submission unavailable — analyze again when ready','Not accepted'); }
  } finally {
    if (currentToken === token) { pending = false; validate(); renderApply(); if (selectedId) { renderReport(); poll(currentToken,selectedId); } }
  }
});
$('apply').addEventListener('click',() => {
  if (!canApply(displayed,draft,revision,token,pending) || pollStopped && displayed.report.status !== 'COMPLETED') return;
  draft.entries = removeSuggestions(draft.entries,displayed.report.result.removalEntryIds);
  displayed.applied = true; changeDraft(); renderEditor(); renderApply();
});
renderEditor();
