export function newEntry() { return {entryId:crypto.randomUUID(),title:'',artist:'',locked:false}; }
export function formatDuration(ms) { return `${Math.floor(ms / 60000)}:${String(Math.floor(ms / 1000) % 60).padStart(2,'0')}`; }
export function formatBudget(ms) { return ms > 0 && ms < 1000 ? 'less than 0:01' : formatDuration(ms); }
export function validateDraft(draft) {
  const errors = {};
  const text = (value,path) => {
    if (!value.trim() || [...value.trim()].length > 200) errors[path] = 'Use 1–200 characters.';
  };
  text(draft.name,'name');
  const minutes = Number(draft.minutes), seconds = Number(draft.seconds);
  if (!/^\d+$/.test(draft.minutes) || !/^\d+$/.test(draft.seconds) || minutes > 1440 || seconds > 59 ||
      (minutes*60+seconds)*1000 < 1 || (minutes*60+seconds)*1000 > 86400000) errors.time = 'Enter a positive time limit up to 24 hours.';
  if (draft.entries.length < 3 || draft.entries.length > 5) errors.entries = '3–5 tracks required to analyze.';
  draft.entries.forEach((entry,i) => { text(entry.title,`entries[${i}].title`); text(entry.artist,`entries[${i}].artist`); });
  return errors;
}
export function snapshotOf(draft) {
  if (Object.keys(validateDraft(draft)).length) throw new Error('Invalid draft');
  return {name:draft.name.trim(),timeLimitMs:(Number(draft.minutes)*60+Number(draft.seconds))*1000,
    entries:draft.entries.map(entry => ({...entry,title:entry.title.trim(),artist:entry.artist.trim()}))};
}
export function canApply(displayed,draft,revision,token,pending) {
  if (!displayed || pending || displayed.token !== token || displayed.revision !== revision || displayed.applied ||
      displayed.report.status !== 'COMPLETED' || displayed.report.result?.outcome !== 'CUTS_SUGGESTED') return false;
  const original = displayed.report.snapshot.entries;
  return original.length === draft.entries.length && original.every((entry,i) => entry.entryId === draft.entries[i].entryId);
}
export function removeSuggestions(entries,ids) {
  const set = new Set(ids);
  if (!ids.length || set.size !== ids.length || ids.some(id => !entries.some(e => e.entryId === id && !e.locked))) throw new Error('Invalid suggestions');
  return entries.filter(entry => !set.has(entry.entryId));
}
