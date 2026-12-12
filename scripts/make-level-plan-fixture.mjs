// Builds tests/fixtures/shadow-gas-arrow.xml headlessly through the app's engine: a Gas Arrow-style
// Shadow (Infiltrator) levelling plan authored as three tree sets, each a checkpoint:
//   "Dagger start"                 (level stated in the build notes: level 1)
//   "Level 22 - Gas Arrow"         (level in the title)
//   "Level 31 - Detonating Arrow"  (level in the title)
// Each stage spends exactly the points PoB2 allows at that level (Build.lua rules, read from the engine)
// by walking the tree from the Shadow start towards the nearest notable, one adjacent node at a time.
// Usage: node scripts/make-level-plan-fixture.mjs
import assert from 'node:assert/strict';
import { writeFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { boot, native10, root, assets } from '../tests/harness.mjs';
import { readFileSync } from 'node:fs';

const { request, forge } = await boot();
const tree = native10();
const shadow = tree.classes.find(c => c.name === 'Shadow');
await request('loadBuild', { xml: readFileSync(resolve(assets, 'blank.xml'), 'utf8') });
await forge('forgeSetCharacter', { level: 31, classId: shadow.integerId, ascendancyId: shadow.ascendancies.findIndex(a => a.name === 'Infiltrator') + 1 });
const plan = async () => forge('forgeLevelPlan');
const first = await plan();
// PoB2 Build.lua: normal passives available = level - 1 + quest points of the reached act (+ extra).
const questPoints = level => { let q = 0; for (const a of first.acts) if (a.level <= level) q = a.questPoints; return q; };
const budget = level => level - 1 + questPoints(level) + first.extraPoints;
const byId = new Map(tree.nodes.map(n => [String(n.hash), n]));
const adj = new Map(); for (const e of tree.connections) { (adj.get(e.from) || adj.set(e.from, []).get(e.from)).push(e.to); (adj.get(e.to) || adj.set(e.to, []).get(e.to)).push(e.from); }
const active = async () => (await plan()).specs.find(s => s.active);
async function spendTo(target) {
  for (let guard = 0; guard < 200; guard++) {
    const spec = await active(); const used = spec.used - Math.min(spec.weaponSet1, spec.weaponSet2);
    if (used >= target) { assert.equal(used, target, 'stage spends exactly its budget'); return spec; }
    // BFS from the allocated main-tree nodes to the nearest unallocated notable; take its first step.
    const have = new Set(spec.nodes.map(String)); const prev = new Map(); const q = [...have].filter(id => byId.get(id) && !byId.get(id).ascendancy);
    for (const id of q) prev.set(id, null);
    let goal = null;
    while (q.length && !goal) { const id = q.shift(); for (const nb of (adj.get(id) || []).slice().sort((a, b) => a - b)) { const n = byId.get(nb); if (!n || n.ascendancy || prev.has(nb) || n.type === 'classStart') continue; prev.set(nb, id); if (n.type === 'notable') { goal = nb; break; } q.push(nb); } }
    assert.ok(goal, 'a notable is reachable');
    let step = goal; while (!have.has(prev.get(step))) step = prev.get(step);
    await request('allocNode', { nodeId: Number(step) });
  }
  throw new Error('stage did not converge');
}
const stage1 = await active();
const stage2 = await spendTo(budget(22));
const stage3main = await spendTo(budget(31));
const leaveNoTrace = tree.nodes.find(n => n.ascendancy === 'Infiltrator' && n.name === 'Leave No Trace');
await request('allocNode', { nodeId: leaveNoTrace.hash });
const stage3 = await active();
// PoB2's CountAllocNodes keeps ascendancy points out of PointsUsed.
assert.equal(stage3.used, stage3main.used, 'the ascendancy step spends only ascendancy points');
assert.ok(stage3.ascendancy > stage3main.ascendancy, 'Leave No Trace costs ascendancy points');

let xml = (await request('exportBuild')).data.code;
const specMatch = /<Spec [^>]*>[\s\S]*?<\/Spec>/.exec(xml); assert.ok(specMatch);
const spec = specMatch[0];
const make = (title, nodes) => spec.replace('<Spec ', `<Spec title="${title}" `).replace(/nodes="[^"]*"/, `nodes="${nodes.join(',')}"`).replace(/<URL>[\s\S]*?<\/URL>\s*/, '');
const specs = [make('Dagger start', stage1.nodes), make('Level 22 - Gas Arrow', stage2.nodes), make('Level 31 - Detonating Arrow', stage3.nodes)].join('\n\t\t');
xml = xml.replace(/<Tree activeSpec="\d+">[\s\S]*?<\/Tree>/, `<Tree activeSpec="3">\n\t\t${specs}\n\t</Tree>`);
xml = xml.replace(/<Notes>[\s\S]*?<\/Notes>/, '<Notes>Gas Arrow Shadow levelling plan (Forge test fixture).\nDagger start - level 1: daggers until Gas Arrow.\nGas Arrow from level 22, Detonating Arrow from level 31.</Notes>');
xml = xml.replace(/<SkillSet id="1"\/>/, '<SkillSet id="1">\n\t\t\t<Skill enabled="true" label="Gas Arrow" mainActiveSkill="1"><Gem nameSpec="Gas Arrow" level="20" quality="0" enabled="true"/></Skill>\n\t\t\t<Skill enabled="true" label="Detonating Arrow" mainActiveSkill="1"><Gem nameSpec="Detonating Arrow" level="20" quality="0" enabled="true"/></Skill>\n\t\t</SkillSet>');
assert.equal((await request('loadBuild', { xml })).success, true, 'fixture loads');
const loaded = await plan();
assert.deepEqual(loaded.specs.map(s => s.title), ['Dagger start', 'Level 22 - Gas Arrow', 'Level 31 - Detonating Arrow']);
const gems = (await request('getGems')).data;
const names = JSON.stringify(gems);
assert.ok(names.includes('Gas Arrow') && names.includes('Detonating Arrow'), 'fixture skills resolve');
const out = resolve(root, 'tests/fixtures/shadow-gas-arrow.xml');
writeFileSync(out, xml);
console.log(JSON.stringify({ out, budgets: { 22: budget(22), 31: budget(31) }, used: loaded.specs.map(s => [s.used, s.ascendancy]) }));
