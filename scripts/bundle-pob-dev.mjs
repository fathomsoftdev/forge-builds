// FORGE (our code), 1.0 preview: rebuild the engine's pob-lua.json from a PoB2
// source checkout, the same way PoB Web's upstream/packages/pob-data/bundle-lua.mjs
// does, except that the TreeData versions come from GameVersions.lua instead of a
// hard-coded 0_1..0_5 list (so the 1_0 tree is included).
// Source: upstream/vendor/PathOfBuilding-PoE2, verified file by file against the git
// blob hashes in upstream/pob-dev-files.json (PoB2 dev, commit in pob-dev.lock.json).
// Optional upstream pull-request patches listed in pob-dev.lock.json are applied on top.
// Usage: node scripts/bundle-pob-dev.mjs [--check]
import { readFileSync, writeFileSync, readdirSync, statSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { join, resolve } from 'node:path';
import { applyUnifiedDiff } from './apply-diff.mjs';

const root = resolve(import.meta.dirname, '..');
const pobRoot = resolve(root, 'upstream/vendor/PathOfBuilding-PoE2');
const lock = JSON.parse(readFileSync(resolve(root, 'pob-dev.lock.json'), 'utf8'));
const listed = JSON.parse(readFileSync(resolve(root, 'upstream/pob-dev-files.json'), 'utf8'));
const gitBlob = data => createHash('sha1').update(Buffer.concat([Buffer.from(`blob ${data.length}\0`), data])).digest('hex');
for (const [path, , sha] of listed) {
  if (gitBlob(readFileSync(join(pobRoot, path))) !== sha) throw new Error('PoB2 source differs from commit ' + lock.commit + ': ' + path);
}

const files = {};
const add = (fsPath, virtualPath) => { files[virtualPath] = readFileSync(fsPath, 'utf8'); };
function addDir(dir, prefix) {
  for (const entry of readdirSync(dir, { recursive: true }).map(String).sort()) {
    if (!entry.endsWith('.lua')) continue;
    const full = join(dir, entry);
    if (statSync(full).isFile()) add(full, prefix + '/' + entry.replace(/\\/g, '/'));
  }
}
for (const f of ['Launch.lua', 'GameVersions.lua']) add(join(pobRoot, 'src', f), 'src/' + f);
addDir(join(pobRoot, 'src/Modules'), 'src/Modules');
addDir(join(pobRoot, 'src/Classes'), 'src/Classes');
addDir(join(pobRoot, 'src/Data'), 'src/Data');
const versions = [...files['src/GameVersions.lua'].match(/treeVersionList\s*=\s*\{([^}]*)\}/)[1].matchAll(/"([^"]+)"/g)].map(m => m[1]);
for (const ver of versions) add(join(pobRoot, `src/TreeData/${ver}/tree.lua`), `src/TreeData/${ver}/tree.lua`);
add(join(pobRoot, 'src/TreeData/legion/tree-legion.lua'), 'src/TreeData/legion/tree-legion.lua');
addDir(join(pobRoot, 'runtime/lua'), 'runtime/lua');
add(join(pobRoot, 'manifest.xml'), 'src/manifest.xml');

// Upstream pull requests not merged yet (each pinned by head commit and diff hash).
for (const pr of lock.pullRequests || []) {
  const raw = readFileSync(resolve(root, pr.diff));
  if (createHash('sha256').update(raw).digest('hex') !== pr.sha256) throw new Error('Pinned PR diff changed: ' + pr.diff);
  // The PR's own test files (spec/) are not part of the engine bundle.
  const diff = raw.toString('utf8').split(/(?=^diff --git )/m).filter(s => !/^diff --git a\/spec\//.test(s)).join('');
  for (const [path, patched] of Object.entries(applyUnifiedDiff(diff, path => files[path]))) {
    if (!(path in files)) throw new Error('PR ' + pr.number + ' patches a file outside the engine bundle: ' + path);
    files[path] = patched;
  }
}

// FORGE (our code): our own 1.0 tree parsing, only for lines no upstream code (dev or
// the pinned PRs) parses. Each rule maps GGG's 1.0 tree wording onto a stat PoB already
// calculates; nothing new is modelled. Every inserted Lua line is tagged "FORGE".
// [path, anchor text, replacement, expected anchor count]
const ourParsing = [
  // 1.0 renames "magnitude of Impales inflicted" to "Impale Magnitude" (10 tree lines).
  ['src/Modules/ModParser.lua', '\t["magnitude of impales inflicted"] = "ImpaleEffect",',
    '\t["magnitude of impales inflicted"] = "ImpaleEffect",\n\t["impale magnitude"] = "ImpaleEffect", -- FORGE (our code): 1.0 tree wording', 1],
  // "Bow Attacks have +#% Surpassing chance to fire an additional Projectile" (5 tree lines):
  // PoB's generic rule turned it into +# projectiles. Same stat as PoB's own unscoped rule, limited to bows.
  ['src/Modules/ModParser.lua', '\t["%+(%d+)%% surpassing chance to fire an additional projectile"] = function(num) return { mod("SurpassingProjectileChance", "BASE", num) } end,',
    '\t["%+(%d+)%% surpassing chance to fire an additional projectile"] = function(num) return { mod("SurpassingProjectileChance", "BASE", num) } end,\n\t["bow attacks have %+(%d+)%% surpassing chance to fire an additional projectile"] = function(num) return { mod("SurpassingProjectileChance", "BASE", num, nil, ModFlag.Bow) } end, -- FORGE (our code): 1.0 tree wording', 1],
  // Keystone Indomitable Will: "Modifiers which add a percentage of maximum Energy Shield to your
  // Stun or Ailment Threshold add a percentage of maximum Mana ... instead". PoB's three rules for
  // those modifiers (dev + PR #2704) now add the Mana version while the keystone is allocated.
  ['src/Modules/ModParser.lua', 'return { mod(firstToUpper(statType) .. "Threshold", "BASE", 1, { type = "PercentStat", stat = "EnergyShield", percent = num }) }',
    'return forgeEnergyShieldThreshold(statType, num) -- FORGE (our code): Indomitable Will', 3],
  ['src/Modules/ModParser.lua', '\nlocal specialModList = {',
    `
-- FORGE (our code), 1.0 keystone Indomitable Will: a percentage of maximum Energy Shield added to
-- Stun or Ailment Threshold becomes the same percentage of maximum Mana. Freeze Threshold is not
-- named by the keystone and is left unchanged.
local function forgeEnergyShieldThreshold(statType, num)
	local name = firstToUpper(statType) .. "Threshold"
	if name ~= "StunThreshold" and name ~= "AilmentThreshold" then
		return { mod(name, "BASE", 1, { type = "PercentStat", stat = "EnergyShield", percent = num }) }
	end
	return {
		mod(name, "BASE", 1, { type = "PercentStat", stat = "EnergyShield", percent = num }, { type = "Condition", var = "IndomitableWill", neg = true }),
		mod(name, "BASE", 1, { type = "PercentStat", stat = "Mana", percent = num }, { type = "Condition", var = "IndomitableWill" }),
	}
end
local specialModList = {
	["modifiers which add a percentage of maximum energy shield to your stun or ailment threshold add a percentage of maximum mana to your stun or ailment threshold instead"] = { flag("Condition:IndomitableWill") }, -- FORGE (our code)`, 1],
];
for (const [path, from, to, count] of ourParsing) {
  const found = files[path].split(from).length - 1;
  if (found !== count) throw new Error(`Our parsing anchor changed (${found}/${count}): ${path}: ${from.slice(0, 80)}`);
  files[path] = files[path].split(from).join(to);
}

// FORGE (our code): PoB2 dev uses compound assignment (x += 1, s ..= t), which its
// desktop LuaJIT accepts but the app's Lua 5.2 WASM runtime does not. Rewrite each
// such statement to plain Lua (x = x + (1)). Purely syntactic; the count is pinned so
// a new upstream use cannot slip through unconverted.
const compound = /(^|[\s;])([A-Za-z_][\w.]*(?:\[[^\]\n]*\])?)\s*(\+|-|\*|\/|\.\.|%|\^)=\s*(.+?)(?=\s+(?:elseif|else|end)\b|\s*$)/gm;
let rewrites = 0;
for (const [path, text] of Object.entries(files)) {
  if (!path.endsWith('.lua')) continue;
  const next = text.split('\n').map(line => {
    const code = line.replace(/--.*$/, '');
    if (!/(\+|-|\*|\/|\.\.|%|\^)=/.test(code)) return line;
    return line.replace(compound, (m, lead, target, op, expr, offset, whole) => {
      const before = whole.slice(0, offset);
      if ((before.match(/"/g) || []).length % 2 || (before.match(/'/g) || []).length % 2) return m; // inside a string
      rewrites++;
      return `${lead}${target} = ${target} ${op} (${expr})`;
    });
  }).join('\n');
  files[path] = next;
}
if (rewrites !== lock.compoundAssignments) throw new Error(`Compound assignment rewrites: ${rewrites}, pinned ${lock.compoundAssignments}; review the new upstream uses`);

// FORGE (our code): bare `continue` statements (PoB2's LuaJIT extension) become Lua 5.2
// `goto forge_continue_N` with the label placed right before the innermost loop's `end`
// (a label at the end of a block is legal past local declarations in Lua 5.2).
function rewriteContinue(text) {
  const tokens = [];
  const re = /--\[(=*)\[[\s\S]*?\]\1\]|--[^\n]*|\[(=*)\[[\s\S]*?\]\2\]|"(?:\\[\s\S]|[^"\\\n])*"|'(?:\\[\s\S]|[^'\\\n])*'|[A-Za-z_]\w*/g;
  for (let m; (m = re.exec(text));) if (/^[A-Za-z_]/.test(m[0])) tokens.push({ word: m[0], at: m.index });
  const stack = [], inserts = [];
  let awaitingDo = 0, labels = 0;
  let prev = '';
  for (const t of tokens) {
    const w = t.word;
    const before = prev; prev = w;
    if (w === 'while' || w === 'for') { stack.push({ loop: true }); awaitingDo++; }
    else if (w === 'do') { if (awaitingDo) awaitingDo--; else stack.push({ loop: false }); }
    else if (w === 'if') stack.push({ loop: false });
    else if (w === 'function') stack.push({ loop: false, fn: true });
    else if (w === 'repeat') stack.push({ loop: true, repeat: true });
    else if (w === 'end' || w === 'until') {
      const block = stack.pop();
      if (!block) throw new Error('Unbalanced Lua block while rewriting continue');
      if (block.label) {
        if (block.repeat) throw new Error('continue inside repeat-until is not rewritten');
        inserts.push({ at: t.at, text: `::${block.label}:: ` });
      }
    } else if (w === 'continue' && before !== 'goto' && text[t.at - 1] !== ':') {
      const loop = [...stack].reverse().find(b => b.loop || b.fn);
      if (!loop || !loop.loop) throw new Error('continue outside a loop');
      loop.label ||= `forge_continue_${++labels}`;
      inserts.push({ at: t.at, len: 8, text: `goto ${loop.label}` });
    }
  }
  if (stack.length) throw new Error('Unbalanced Lua blocks while rewriting continue');
  let out = text;
  for (const ins of inserts.sort((a, b) => b.at - a.at)) out = out.slice(0, ins.at) + ins.text + out.slice(ins.at + (ins.len || 0));
  return { out, count: inserts.filter(i => i.len).length };
}
let continues = 0;
for (const [path, text] of Object.entries(files)) {
  if (!path.endsWith('.lua') || !/\bcontinue\b/.test(text.replace(/goto continue|::continue::/g, ''))) continue;
  const { out, count } = rewriteContinue(text);
  files[path] = out; continues += count;
}
if (continues !== lock.continueStatements) throw new Error(`continue rewrites: ${continues}, pinned ${lock.continueStatements}`);

// FORGE (our code): the remaining PoB2 LuaJIT extensions (safe navigation `a?.b`,
// arrow lambdas `|a| -> e`) appear at only a few sites; rewrite each one by exact text
// to its plain Lua meaning. Every site must match exactly once.
const sites = [
  ['src/Modules/BuildExportPoE2.lua', 'local activeId = activeGem.gemData?.gameId', 'local activeId = activeGem.gemData and activeGem.gemData.gameId'],
  ['src/Modules/BuildExportPoE2.lua', 'gem.enabled ~= false and gem.gemData?.grantedEffect.support then', 'gem.enabled ~= false and gem.gemData and gem.gemData.grantedEffect.support then'],
  ['src/Modules/BuildExportPoE2.lua', 'local supId = gem.gemData?.gameId', 'local supId = gem.gemData and gem.gemData.gameId'],
  ['src/Modules/BuildExportPoE2.lua', 'specIndex = loadout?.specId,', 'specIndex = loadout and loadout.specId,'],
  ['src/Modules/BuildExportPoE2.lua', 'skillSetId = loadout?.skillSetId,', 'skillSetId = loadout and loadout.skillSetId,'],
  ['src/Modules/BuildExportPoE2.lua', 'itemSetId = loadout?.itemSetId,', 'itemSetId = loadout and loadout.itemSetId,'],
  ['src/Modules/CalcOffence.lua', '__index = |_, key| -> skillCfg.skillCond[key] or cfg.skillCond[key] }', '__index = function(_, key) return skillCfg.skillCond[key] or cfg.skillCond[key] end }'],
  ['src/Modules/ModParser.lua', 'local skillType = SkillType?.[skillTypeMap[skillTypeMaybe]]', 'local skillType = SkillType and SkillType[skillTypeMap[skillTypeMaybe]]'],
  ['src/Classes/GemTooltip.lua', 'local isSupport = displayInstance.gemData?.gemType == "Support"', 'local isSupport = (displayInstance.gemData and displayInstance.gemData.gemType) == "Support"'],
  ['src/Classes/Item.lua', 'local baseTypeId = self.baseTypeIds?.[index]', 'local baseTypeId = self.baseTypeIds and self.baseTypeIds[index]'],
  ['src/Classes/Item.lua', 'data.itemBasesByName[data.itemBases[baseTypeId]?.name]', 'data.itemBasesByName[data.itemBases[baseTypeId] and data.itemBases[baseTypeId].name]'],
  ['src/Classes/PassiveTreeView.lua', 'and not (node.name == hoverNode?.name)', 'and not (node.name == (hoverNode and hoverNode.name))'],
];
for (const [path, from, to] of sites) {
  if (files[path].split(from).length !== 2) throw new Error('Pinned LuaJIT-extension site changed: ' + path + ': ' + from);
  files[path] = files[path].replace(from, () => to);
}

const json = JSON.stringify({ files });
const exportArg = process.argv.find(a => a.startsWith('--output='));
const out = exportArg ? resolve(exportArg.slice('--output='.length)) : resolve(root, 'app/src/main/assets/data/pob-lua.json');
if (process.argv.includes('--check')) {
  if (readFileSync(out, 'utf8') !== json) throw new Error('Bundled pob-lua.json is stale; run node scripts/bundle-pob-dev.mjs');
  console.log('PASS: pob-lua.json matches PoB2 dev ' + lock.commit.slice(0, 10) + ' + ' + (lock.pullRequests || []).length + ' pinned PR patches');
} else {
  writeFileSync(out, json, exportArg ? {flag:'wx'} : undefined);
  console.log(JSON.stringify({ files: Object.keys(files).length, treeVersions: versions, bytes: Buffer.byteLength(json), sha256: createHash('sha256').update(json).digest('hex') }));
}
