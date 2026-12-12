// FORGE (our code): strict unified-diff applier for pinned upstream PR diffs
// (no git on this machine). Every hunk must match its context exactly; a hunk may
// move by line offset (upstream dev moved on) but is never fuzzed. New files are allowed.
export function applyUnifiedDiff(diff, read) {
  const out = {};
  const lines = diff.split('\n');
  let i = 0;
  while (i < lines.length) {
    if (!lines[i].startsWith('--- ')) { i++; continue; }
    const from = lines[i].slice(4).replace(/^a\//, '').trim(), to = lines[i + 1].slice(4).replace(/^b\//, '').trim();
    i += 2;
    const path = to === '/dev/null' ? from : to;
    const original = from === '/dev/null' ? '' : (out[path] ?? read(path));
    if (original === undefined) throw new Error('Diff targets a missing file: ' + path);
    const eol = original.includes('\r\n') ? '\r\n' : '\n';
    let text = original.split(/\r?\n/);
    let shift = 0;
    while (i < lines.length && lines[i].startsWith('@@')) {
      const m = lines[i].match(/^@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@/);
      if (!m) throw new Error('Bad hunk header in ' + path);
      i++;
      const oldLines = [], newLines = [];
      while (i < lines.length && !lines[i].startsWith('@@') && !lines[i].startsWith('diff --git') && !lines[i].startsWith('--- ')) {
        const l = lines[i];
        if (l.startsWith('\\')) { i++; continue; }
        if (l.startsWith(' ') || l === '') { oldLines.push(l.slice(1)); newLines.push(l.slice(1)); }
        else if (l.startsWith('-')) oldLines.push(l.slice(1));
        else if (l.startsWith('+')) newLines.push(l.slice(1));
        else break;
        i++;
      }
      // Trailing blank context created by split('\n') at end of the diff.
      while (oldLines.length && newLines.length && oldLines.at(-1) === '' && newLines.at(-1) === '' && i >= lines.length) { oldLines.pop(); newLines.pop(); }
      const expected = Math.max(0, Number(m[1]) - 1 + shift);
      const matches = at => oldLines.every((l, k) => text[at + k] === l);
      let at = -1;
      for (let d = 0; d < text.length && at < 0; d++) {
        if (expected + d <= text.length - oldLines.length && matches(expected + d)) at = expected + d;
        else if (d && expected - d >= 0 && matches(expected - d)) at = expected - d;
      }
      if (oldLines.length === 0) at = Math.min(expected, text.length);
      if (at < 0) throw new Error('Hunk does not apply to ' + path + ' near line ' + m[1]);
      text.splice(at, oldLines.length, ...newLines);
      shift = at - (Number(m[1]) - 1) + newLines.length - oldLines.length;
    }
    out[path] = text.join(eol);
  }
  return out;
}
