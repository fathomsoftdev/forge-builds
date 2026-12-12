// Android layout and drawing invariants that can be checked without a device.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const source = name => readFileSync(new URL(`../app/src/main/java/com/forge/builds/${name}.java`, import.meta.url), 'utf8');
const activity = source('MainActivity');
const slider = activity.slice(activity.indexOf('private void levelSlider('), activity.indexOf('private static String shortTitle('));
assert.match(slider, /TextView status\s*=\s*levelSummaryLine\(/, 'slider status must have a stable one-line height');
assert.match(slider, /TextView budget\s*=\s*levelSummaryLine\(/, 'point budget must have a stable one-line height');
const summary = activity.slice(activity.indexOf('private TextView levelSummaryLine('), activity.indexOf('private static String shortTitle('));
assert.match(summary, /\.setLines\(1\)/, 'both preview lines reserve exactly one line even with no text');
assert.match(summary, /\.setEllipsize\(TextUtils\.TruncateAt\.END\)/, 'long checkpoint names and budgets fit the preview controls');
assert.match(slider, /box\.addView\(scroller,\s*new LinearLayout\.LayoutParams\(-1,\s*u\.dp\(48\)\)\)/,
  'asynchronous checkpoint buttons must fit their reserved row');
const scrub = activity.slice(activity.indexOf('private void showLevel('), activity.indexOf('private void endLevelPreview('));
assert.doesNotMatch(scrub, /\b(?:mutate|editXml|persist|render|fit|focus)\(/,
  'scrubbing changes the preview layer without editing the build or reframing the canvas');

const tree = source('PassiveTreeView');
const preview = tree.slice(tree.indexOf('void preview('), tree.indexOf('boolean previewing('));
assert.doesNotMatch(preview, /\b(?:allocated\.|offsetX\s*=|offsetY\s*=|zoom\s*=|fit\()/,
  'the preview layer preserves the saved allocation and viewport');
const draw = tree.slice(tree.indexOf('void onDraw('), tree.indexOf('private void drawLabels('));
assert.match(draw, /for\(int i=0;i<nodes\.size\(\);i\+\+\)/, 'the renderer traverses the full visible tree at zero allocations');
assert.match(draw, /drawBitmap\(on\?treeArt\.skills:treeArt\.skillsInactive/, 'inactive nodes still use the bundled artwork');
assert.doesNotMatch(draw, /HALF_GRAY/, 'the already-inactive sprite must remain readable when allocation is empty');
console.log('PASS: stable level controls, retained viewport and allocation, and visible inactive tree artwork');
