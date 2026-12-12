import {test} from 'node:test';
import assert from 'node:assert/strict';
import {newEntry,validateDraft,snapshotOf,canApply,removeSuggestions,formatDuration,formatBudget} from '../../main/resources/static/editor-model.js';

const draft = () => ({name:'A set',minutes:'13',seconds:'0',entries:[0,1,2,3].map(i => ({...newEntry(),title:`Track ${i}`,artist:'Artist',locked:i===0}))});
const displayed = d => ({token:1,revision:4,applied:false,report:{status:'COMPLETED',snapshot:snapshotOf(d),result:{outcome:'CUTS_SUGGESTED'}}});
test('input validation and immutable snapshot use integer milliseconds',() => {
  const d = draft(); assert.deepEqual(validateDraft(d),{}); const s = snapshotOf(d); assert.equal(s.timeLimitMs,780000);
  d.entries[0].title='Changed'; assert.equal(s.entries[0].title,'Track 0');
  for (const minutes of ['-1','1.1','1e1','1441','']) { d.minutes=minutes; assert.ok(validateDraft(d).time); }
  d.minutes='1440';d.seconds='0';assert.ok(!validateDraft(d).time);d.seconds='1';assert.ok(validateDraft(d).time);
});
test('apply requires exact captured revision even after undo, current selection, and no pending submit',() => {
  const d=draft(), view=displayed(d); assert.ok(canApply(view,d,4,1,false));
  assert.ok(!canApply(view,d,5,1,false)); assert.ok(!canApply(view,d,6,1,false));
  assert.ok(!canApply(view,d,4,2,false)); assert.ok(!canApply(view,d,4,1,true)); view.applied=true; assert.ok(!canApply(view,d,4,1,false));
});
test('nonadjacent ID removals preserve duplicate songs, order and locks',() => {
  const d=draft();d.entries.forEach(e=>e.title='Same song'); const old=d.entries.slice();
  const remaining=removeSuggestions(d.entries,[old[1].entryId,old[3].entryId]); assert.deepEqual(remaining,[old[0],old[2]]); assert.equal(d.entries.length,4);
  assert.throws(()=>removeSuggestions(d.entries,[old[0].entryId])); assert.throws(()=>removeSuggestions(d.entries,['foreign']));
  assert.throws(()=>removeSuggestions(d.entries,[old[1].entryId,old[1].entryId]));
});
test('fewer than three retained entries require editing; empty set is valid to apply',() => {
  const d=draft();d.entries.forEach(e=>e.locked=false); d.entries=removeSuggestions(d.entries,d.entries.map(e=>e.entryId));
  assert.equal(d.entries.length,0);assert.ok(validateDraft(d).entries);
});
test('display does not wrap at 60 minutes or call positive subsecond budget exact fit',() => {
  assert.equal(formatDuration(3661000),'61:01');assert.equal(formatDuration(123456),'2:03');assert.equal(formatBudget(1),'less than 0:01');
});
