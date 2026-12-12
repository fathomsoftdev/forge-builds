// Passive tree art for the native renderer, from GGG's official PoE2 skill tree export
// (github.com/grindinggear/poe2-skilltree-export @ 73854d1, vendored byte-for-byte in
// upstream/ggg-skilltree-1_0 and pinned by files.lock.json). The sheets are copied
// unmodified; this script only writes an index that maps each node to its sprite rects:
//   - icons: GGG's skills.json (active) and skills-disabled.json (inactive), by node icon path
//     and node kind (normal / notable / keystone prefixes), exactly as PoB2's converter keys them;
//   - frames: GGG's frame.json, with PoB2's 1_0 tree.lua nodeOverlay table per node kind;
//   - masteries: tree.lua isOnlyImage nodes (group centre art) with GGG's mastery-effect sheets;
//   - backgrounds: GGG's background-<class>.json (class<Name>:Class0 = class, Class1..N = ascendancies)
//     and group-background.json (startNode MainCircle);
//   - class overrides: GGG data.json classes[].overridePairs / ascendancies[].overridePairs ->
//     skillOverrides (e.g. Shadow's own Nimble Hands art on the Flow Like Water node).
// Geometry is not touched: positions stay those of native-tree-1_0.json (PoB2 tree.lua).
// Usage: node scripts/prepare-tree-art.mjs [--check]
import { readFileSync, writeFileSync, mkdirSync, existsSync, readdirSync } from 'node:fs';
import { resolve } from 'node:path';
import { createHash } from 'node:crypto';
import { pathToFileURL } from 'node:url';

const root = resolve(import.meta.dirname, '..');
const check = process.argv.includes('--check');
const ggg = resolve(root, 'upstream/ggg-skilltree-1_0');
const assets = resolve(root, 'app/src/main/assets');
const out = resolve(assets, 'tree-art');
const lock = JSON.parse(readFileSync(resolve(ggg, 'files.lock.json'), 'utf8'));
if (lock.commit !== '73854d1d3484e99dac5a4f82f3b6e0ab9ee45c18') throw new Error('Unexpected GGG export commit');
const sha256 = (b) => createHash('sha256').update(b).digest('hex');
const gitBlob = (b) => createHash('sha1').update(Buffer.concat([Buffer.from('blob ' + b.length + '\0'), b])).digest('hex');
const pinned = new Map();
for (const f of lock.files) {
  const bytes = readFileSync(resolve(ggg, f.path));
  if (bytes.length !== f.bytes || sha256(bytes) !== f.sha256 || gitBlob(bytes) !== f.gitBlob) throw new Error('GGG export file changed: ' + f.path);
  pinned.set(f.path, bytes);
}
const sheet = (name) => JSON.parse(pinned.get('assets/' + name + '.json').toString('utf8'));
const data = JSON.parse(pinned.get('data.json').toString('utf8'));

// PoB2's own 1_0 tree.lua (same loader as prepare-tree-1_0.mjs) for the nodeOverlay table and mastery positions.
const bundle = JSON.parse(readFileSync(resolve(assets, 'data/pob-lua.json'), 'utf8')).files;
let dkjson = bundle['runtime/lua/dkjson.lua'];
dkjson = dkjson.replace('local concat = table.concat', 'local concat = table.concat\nlocal sort = table.sort').replace(/table\.sort\(/g, 'sort(');
const { default: createModule } = await import(pathToFileURL(resolve(assets, 'wasm/lua.mjs')).href);
const Module = await createModule({ wasmBinary: readFileSync(resolve(assets, 'wasm/lua.wasm')), print() {}, printErr() {} });
const exec = Module.cwrap('bridge_exec', 'string', ['string']); Module.cwrap('bridge_init', 'number', [])();
try { Module.FS.mkdir('/lua'); } catch {}
Module.FS.writeFile('/lua/dkjson.lua', dkjson); Module.FS.writeFile('/tree.lua', bundle['src/TreeData/1_0/tree.lua']);
const err = exec('package.path = "/lua/?.lua;" .. package.path\nlocal tree = dofile("/tree.lua")\nlocal f = io.open("/tree.json", "w") f:write(require("dkjson").encode(tree)) f:close()');
if (err) throw new Error(err);
const tree = JSON.parse(Module.FS.readFile('/tree.json', { encoding: 'utf8' }));

const rect = (f) => [f.frame.x, f.frame.y, f.frame.w, f.frame.h];
function byPrefix(json, suffix) {
  const outMap = { normal: {}, notable: {}, keystone: {} };
  for (const [key, f] of Object.entries(json.frames)) {
    const at = key.indexOf(':'); const prefix = key.slice(0, at), path = key.slice(at + 1);
    for (const kind of Object.keys(outMap)) if (prefix === kind + suffix) outMap[kind][path] = rect(f);
  }
  return outMap;
}
const skills = sheet('skills'), disabled = sheet('skills-disabled');
const icons = byPrefix(skills, 'Active'), iconsInactive = byPrefix(disabled, 'Inactive');
const frames = Object.fromEntries(Object.entries(sheet('frame').frames).map(([k, f]) => [k.replace(/^frame:/, ''), rect(f)]));
const masteryActive = {}, masteryInactive = {};
for (const [k, f] of Object.entries(sheet('mastery-effect-active').frames)) masteryActive[k.slice(k.indexOf(':') + 1)] = rect(f);
for (const [k, f] of Object.entries(sheet('mastery-effect-disabled').frames)) masteryInactive[k.slice(k.indexOf(':') + 1)] = rect(f);
const backgrounds = {};
const sheetFiles = ['skills.webp', 'skills-disabled.webp', 'frame.webp', 'mastery-effect-active.webp', 'mastery-effect-disabled.webp', 'group-background.webp'];
for (const f of lock.files) {
  const m = /^assets\/(background-[a-z]+)\.json$/.exec(f.path); if (!m) continue;
  const json = sheet(m[1]); sheetFiles.push(json.meta.image);
  for (const [k, fr] of Object.entries(json.frames)) backgrounds[k] = { file: json.meta.image, rect: rect(fr) };
}
const groupBg = sheet('group-background').frames;
const startCircle = { bg: rect(groupBg['startNode:MainCircle']), active: rect(groupBg['startNode:MainCircleActive']) };
const sheets = {};
for (const name of ['skills', 'skills-disabled', 'frame', 'mastery-effect-active', 'mastery-effect-disabled', 'group-background']) { const m = sheet(name).meta; sheets[name] = { file: m.image, w: m.size.w, h: m.size.h, scale: Number(m.scale) }; }

// Frames per node kind: PoB2 1_0 tree.lua nodeOverlay (Normal/Notable/Keystone/...), per-node nodeOverlay wins.
const overlay = tree.nodeOverlay;
const kindOverlay = { normal: overlay.Normal, notable: overlay.Notable, keystone: overlay.Keystone, jewel: overlay.Socket || overlay.Jewel || { alloc: 'JewelFrameAllocated', path: 'JewelFrameCanAllocate', unalloc: 'JewelFrameUnallocated' }, ascendancyStart: { alloc: 'AscendancyStartNode', path: 'AscendancyStartNode', unalloc: 'AscendancyStartNode' } };
for (const [kind, o] of Object.entries(kindOverlay)) for (const s of ['alloc', 'path', 'unalloc']) if (!frames[o[s]]) throw new Error('Missing frame ' + o[s] + ' for ' + kind);

// Masteries: group-centre art (isOnlyImage) at its tree.lua position; lit when a node of its group is taken.
const { orbitRadii, orbitAnglesByOrbit, skillsPerOrbit } = tree.constants;
const masteries = [];
for (const n of Object.values(tree.nodes)) {
  if (!n.isOnlyImage || !n.activeEffectImage) continue;
  const g = tree.groups[n.group - 1]; const r = orbitRadii[n.orbit] || 0;
  let a = 0; if (r) a = orbitAnglesByOrbit && orbitAnglesByOrbit[n.orbit] ? orbitAnglesByOrbit[n.orbit][n.orbitIndex] : 2 * Math.PI * n.orbitIndex / skillsPerOrbit[n.orbit];
  const members = (g.nodes || []).map(Number).filter((id) => id !== n.skill && tree.nodes[id] && !tree.nodes[id].isOnlyImage);
  masteries.push([Math.round((g.x + r * Math.sin(a)) * 10) / 10, Math.round((g.y - r * Math.cos(a)) * 10) / 10, n.activeEffectImage, members]);
}
masteries.sort((a, b) => a[0] - b[0] || a[1] - b[1]);
const masteryMissing = masteries.filter((m) => !masteryActive[m[2]] || !masteryInactive[m[2]]).length;

// Class overrides from GGG data.json.
const overrides = {}; let overrideMissing = 0, overrideCount = 0;
const native10 = JSON.parse(readFileSync(resolve(assets, 'data/native-tree-1_0.json'), 'utf8'));
const typeOf = new Map(native10.nodes.map((n) => [String(n.hash), n.type]));
function addPairs(owner, pairs) {
  if (!pairs || typeof pairs !== 'object') return;
  for (const [hash, id] of Object.entries(pairs)) {
    const o = data.skillOverrides[String(id)]; if (!o) throw new Error('Unknown skill override ' + id);
    const type = typeOf.get(hash); if (!type) continue; // node not on PoB's 1_0 tree
    overrideCount++; if (!iconKind(type, o.icon)) overrideMissing++;
    (overrides[owner] ||= {})[hash] = [o.name, o.icon];
  }
}
for (const c of data.classes) { addPairs(c.name, c.overridePairs); for (const a of c.ascendancies || []) addPairs(a.name, a.overridePairs); }

// The renderer's lookup (TreeArt.java): the node's own kind first, then any kind with the same art
// (two Duelist overrides put a small-passive icon on a notable). 0.5 paths end in .dds; the export
// names the same art .png.
function iconKind(type, path) {
  path = path.replace(/\.dds$/, '.png');
  for (const k of [type, 'notable', 'normal', 'keystone']) if (icons[k] && icons[k][path] && iconsInactive[k][path]) return k;
  return null;
}
// Coverage for both native trees (0.5 by icon path; the export is the 1.0 art).
function coverage(file) {
  const t = JSON.parse(readFileSync(resolve(assets, 'data/' + file), 'utf8'));
  const c = { nodes: t.nodes.length, icon: 0, frameOnly: 0, fallback: 0, fallbackNames: [] };
  for (const n of t.nodes) {
    if (icons[n.type]) { if (iconKind(n.type, n.icon)) c.icon++; else { c.fallback++; if (c.fallbackNames.length < 12) c.fallbackNames.push(n.name); } }
    else if (kindOverlay[n.type] || n.nodeOverlay) c.frameOnly++; else c.fallback++;
  }
  return c;
}
const cov = { '1_0': coverage('native-tree-1_0.json'), '0_5': coverage('native-tree.json'), masteries: { total: masteries.length, missing: masteryMissing }, overrides: { total: overrideCount, missing: overrideMissing } };
const index = {
  source: { repository: lock.repository, commit: lock.commit, note: 'GGG official PoE2 passive tree export; sheets copied unmodified. Positions come from PoB2 1_0 tree.lua (native-tree-1_0.json).' },
  sheets, icons, iconsInactive, frames, kindOverlay, masteryActive, masteryInactive, backgrounds, startCircle,
  masteries, overrides, coverage: cov,
};
const indexText = JSON.stringify(index);
if (check) {
  if (readFileSync(resolve(out, 'index.json'), 'utf8') !== indexText) throw new Error('Stale tree-art/index.json; run node scripts/prepare-tree-art.mjs');
  for (const f of sheetFiles) if (sha256(readFileSync(resolve(out, f))) !== sha256(pinned.get('assets/' + f))) throw new Error('tree-art/' + f + ' differs from the pinned GGG export');
  const extra = readdirSync(out).filter((f) => f !== 'index.json' && !sheetFiles.includes(f));
  if (extra.length) throw new Error('Unexpected tree-art files: ' + extra.join(', '));
  console.log('PASS: tree art matches GGG export ' + lock.commit.slice(0, 7) + ' (' + sheetFiles.length + ' sheets)');
} else {
  mkdirSync(out, { recursive: true });
  for (const f of sheetFiles) writeFileSync(resolve(out, f), pinned.get('assets/' + f));
  writeFileSync(resolve(out, 'index.json'), indexText);
  console.log('Prepared tree art: ' + sheetFiles.length + ' sheets, index ' + indexText.length + ' bytes');
}
console.log(JSON.stringify(cov, null, 1));
