// 1.0 tree PREVIEW checks against the real bundled engine: the 1_0 tree is PoB's
// latest tree, Duelist/Shadow and their ascendancies select, new keystones and
// ascendancy passives allocate/refund, plans survive export/reimport, and 0.5
// builds keep their own tree. Also measures how many 1.0 stat lines the pinned
// bundled PoB2 dev parser does not understand (why the preview warns about stats).
import assert from 'node:assert/strict';
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { execFileSync } from 'node:child_process';
const root = resolve(import.meta.dirname, '..');
const assets = resolve(root, 'app/src/main/assets');
const warnings = [];
const print = console.log.bind(console);
console.log = (...args) => { const t = args.join(' '); if (t.includes('PoB warning:') || t.includes('OnFrame error') || t.includes('non-fatal')) warnings.push(t); if (!t.includes("Image '") && !t.includes('missing node ')) print(...args); };
const pending = new Map(); let serial = 0;
globalThis.self = { postMessage(m) { if (m.type === 'log') return; const job = pending.get(m._id); if (job) { pending.delete(m._id); job(m); } } };
globalThis.fetch = async path => { const url = new URL(String(path), 'https://engine.forge.invalid/'); const file = resolve(assets, '.' + url.pathname); assert.ok(file.startsWith(assets)); return new Response(readFileSync(file), { headers: { 'Content-Type': url.pathname.endsWith('.wasm') ? 'application/wasm' : 'application/json' } }); };
await import(pathToFileURL(resolve(assets, 'engine/calc-worker.js')).href);
async function request(type, fields = {}, allowError = false) {
  const _id = String(++serial); const p = new Promise(r => pending.set(_id, r));
  await self.onmessage({ data: { type, _id, ...fields } }); const r = await p;
  if (!allowError) assert.ok(!r.error && r.type !== 'error' && !(r.data && r.data.error), JSON.stringify(r).slice(0, 600)); return r;
}
const lua = async code => request('exec', { code });
const forge = async (name, args) => (await request('forge', { name, args })).data;
assert.equal((await request('init')).success, true, 'Engine boots with the 1.0 preview tree');
await lua(`function forgeTreeProbe()
  local s=build.spec
  local alloc={} for id in pairs(s.allocNodes) do alloc[#alloc+1]=id end table.sort(alloc)
  return require('dkjson').encode({treeVersion=s.treeVersion,latest=latestTreeVersion,className=s.curClassName,ascendancy=s.curAscendClassName,allocated=alloc})
end
function forgeParseCoverage(arg)
  local out={}
  for _,version in ipairs({'0_5','1_0'}) do
    local tree=main:LoadTree(version)
    local lines,unparsed,nodes,unparsedNodes,keystones=0,0,0,0,{}
    for _,node in pairs(tree.nodes) do
      if node.sd and #node.sd>0 and not node.isProxy then
        nodes=nodes+1 local bad=false
        for i,_ in ipairs(node.sd) do lines=lines+1 local mod=node.mods and node.mods[i] if not mod or mod.extra or not mod.list then unparsed=unparsed+1 bad=true end end
        if bad then unparsedNodes=unparsedNodes+1 if node.type=='Keystone' then keystones[#keystones+1]=node.dn end end
      end
    end
    table.sort(keystones)
    local detail={}
    for _,node in pairs(tree.nodes) do
      if node.type=='Keystone' and not node.isProxy then
        local d={}
        for i,line in ipairs(node.sd or {}) do local mod=node.mods and node.mods[i] d[#d+1]={line=line,parsed=(mod and mod.list and not mod.extra) and true or false,mods=mod and mod.list and #mod.list or 0} end
        detail[node.dn]=d
      end
    end
    local counts,top={},{}
    for _,node in pairs(tree.nodes) do
      if node.sd and not node.isProxy then
        for i,line in ipairs(node.sd) do local mod=node.mods and node.mods[i] if not mod or mod.extra or not mod.list then local key=line:gsub('%d+%.?%d*','#') counts[key]=(counts[key] or 0)+1 end end
      end
    end
    for line,n in pairs(counts) do top[#top+1]={line=line,count=n} end
    table.sort(top,function(a,b) if a.count~=b.count then return a.count>b.count end return a.line<b.line end)
    for i=#top,81,-1 do top[i]=nil end
    out[version]={lines=lines,unparsed=unparsed,nodes=nodes,unparsedNodes=unparsedNodes,unparsedKeystones=keystones,keystones=detail,topUnparsed=top}
  end
  return require('dkjson').encode(out)
end`);
const native = JSON.parse(readFileSync(resolve(assets, 'data/native-tree-1_0.json'), 'utf8'));
assert.equal(native.treeVersion, '1_0');
const probe0 = await forge('forgeTreeProbe');
assert.equal(probe0.latest, '1_0', 'PoB lists 1_0 as its latest tree');
assert.equal(probe0.treeVersion, '1_0', 'New builds start on the 1.0 tree');
const status = await forge('forgePreviewStatus');
assert.deepEqual(status.unknownUnarmed, [], 'PoB2 dev has unarmed data for every 1.0 class (no placeholder)');

// New-build template used by the app.
const blank = readFileSync(resolve(assets, 'blank.xml'), 'utf8');
assert.ok(blank.includes('treeVersion="1_0"'), 'App new-build template uses the 1.0 tree');
assert.equal((await request('loadBuild', { xml: blank })).success, true, 'App new-build template loads');
assert.equal((await forge('forgeTreeProbe')).treeVersion, '1_0');

const classes = Object.fromEntries(native.classes.map(c => [c.name, c]));
const byName = new Map(native.nodes.map(n => [n.name + '|' + (n.ascendancy || ''), n]));
const results = {};
for (const className of ['Duelist', 'Shadow']) {
  const cls = classes[className]; assert.ok(cls, className + ' exists in the 1.0 tree');
  assert.ok(cls.ascendancies.length >= 2, className + ' has its named ascendancies');
  for (let a = 1; a <= cls.ascendancies.length; a++) {
    await request('loadBuild', { xml: blank });
    await forge('forgeSetCharacter', { level: 90, classId: cls.integerId, ascendancyId: a });
    const p = await forge('forgeTreeProbe');
    assert.equal(p.className, className); assert.equal(p.ascendancy, cls.ascendancies[a - 1].name);
    assert.ok(p.allocated.length >= 1, className + ' start is allocated');
    // An ascendancy passive of the chosen ascendancy.
    const ascName = cls.ascendancies[a - 1].name;
    const ascNode = native.nodes.find(n => n.ascendancy === ascName && n.type === 'notable');
    assert.ok(ascNode, ascName + ' has notable passives');
    const before = (await request('getStats')).data;
    const alloc = await request('allocNode', { nodeId: ascNode.hash });
    assert.equal(alloc.data.success, true);
    assert.ok(alloc.data.allocatedNodes.includes(ascNode.hash), ascName + ' notable ' + ascNode.name + ' allocates');
    results[ascName] = { notable: ascNode.name, pathPoints: alloc.data.allocatedNodes.length - p.allocated.length, lifeBefore: before.Life, lifeAfter: (await request('getStats')).data.Life };
    const refund = await request('deallocNode', { nodeId: ascNode.hash });
    assert.ok(!refund.data.allocatedNodes.includes(ascNode.hash), ascName + ' notable refunds');
  }
}

// Every new 1.0 keystone can be planned from a Duelist and from a Shadow start.
const newKeystones = ['Arcane Archery', 'Embrace the Night', 'Emergency Aid', 'Indomitable Will', 'Trarthan Ingenuity', 'Withering Disintegration'];
const keystoneResults = {};
for (const className of ['Duelist', 'Shadow']) {
  for (const name of newKeystones) {
    const node = byName.get(name + '|'); assert.ok(node, 'Keystone ' + name + ' is in the 1.0 tree');
    await request('loadBuild', { xml: blank });
    await forge('forgeSetCharacter', { level: 100, classId: classes[className].integerId, ascendancyId: 1 });
    const start = (await forge('forgeTreeProbe')).allocated.length;
    const impact = await request('calcNodeImpact', { nodeId: node.hash });
    const alloc = await request('allocNode', { nodeId: node.hash });
    assert.ok(alloc.data.allocatedNodes.includes(node.hash), name + ' allocates from ' + className);
    (keystoneResults[name] ||= {})[className] = { pathPoints: alloc.data.allocatedNodes.length - start, impactPathCount: impact.data.pathCount };
  }
}

// Our Indomitable Will parsing (FORGE): with the keystone, "Add #% of maximum Energy
// Shield to your Stun Threshold" adds that % of maximum Mana instead.
await lua(`function forgeThresholdProbe(arg)
  local o=build.calcsTab.mainOutput
  local fromNode,stats=0,{}
  for _,row in ipairs(build.calcsTab.mainEnv.player.modDB:Tabulate("BASE",nil,"StunThreshold")) do
    if row.mod.source=='Tree:'..arg then fromNode=fromNode+row.value for _,t in ipairs(row.mod) do if t.type=='PercentStat' then stats[#stats+1]=t.stat end end end
  end
  return require('dkjson').encode({stun=o.StunThreshold,mana=o.Mana,es=o.EnergyShield,fromNode=fromNode,activeStats=stats})
end`);
const abasement = native.nodes.find(n => n.name === 'Abasement' && (n.stats || []).includes('Add 30% of maximum Energy Shield to your Stun Threshold'));
assert.ok(abasement, 'Abasement (Add 30% of maximum Energy Shield to your Stun Threshold) is in the 1.0 tree');
await request('loadBuild', { xml: blank });
await forge('forgeSetCharacter', { level: 100, classId: classes.Shadow.integerId, ascendancyId: 1 });
await request('allocNode', { nodeId: abasement.hash });
const withoutWill = await forge('forgeThresholdProbe', abasement.hash);
await request('allocNode', { nodeId: byName.get('Indomitable Will|').hash });
const withWill = await forge('forgeThresholdProbe', abasement.hash);
const indomitableWill = { withoutWill, withWill };
assert.ok(withWill.mana > 0);
assert.deepEqual(withoutWill.activeStats.filter(s => s === 'Mana'), [], 'Without the keystone the node uses Energy Shield');
assert.deepEqual(withWill.activeStats, ['Mana'], 'With Indomitable Will the node uses Mana only');
assert.ok(Math.abs(withWill.fromNode - withWill.mana * 0.30) < 1, 'Abasement adds 30% of maximum Mana: ' + JSON.stringify(indomitableWill));

// A planned 1.0 tree survives export and reimport, and keeps its tree version.
await request('loadBuild', { xml: blank });
await forge('forgeSetCharacter', { level: 100, classId: classes.Shadow.integerId, ascendancyId: 1 });
await request('allocNode', { nodeId: byName.get('Embrace the Night|').hash });
const planned = await forge('forgeTreeProbe');
const exported = (await request('exportBuild')).data.code;
assert.ok(exported.includes('treeVersion="1_0"'), 'Export records the 1.0 tree');
await request('loadBuild', { xml: exported });
const reimported = await forge('forgeTreeProbe');
assert.deepEqual(reimported.allocated, planned.allocated, 'Allocated 1.0 passives survive export/reimport');
assert.equal(reimported.ascendancy, planned.ascendancy);
writeFileSync(resolve(root, 'build/tree-1_0-shadow-plan.xml'), exported);

// 0.5 builds keep their own tree.
const reference = readFileSync(resolve(root, 'tests/fixtures/reference.xml'), 'utf8');
const ref = await request('loadBuild', { xml: reference });
assert.equal((await forge('forgeTreeProbe')).treeVersion, '0_5', 'Imported 0.5 builds stay on the 0.5 tree');
assert.equal((await request('getStats')).data.Life, 1824, '0.5 reference still calculates as before');
assert.ok(ref.allocatedNodes.length > 20);

// Tree version switch = PoB's convert: a 1.0 copy is added, the 0.5 set stays.
const refExport = (await request('exportBuild')).data.code;
const converted = await forge('forgeConvertTree', { version: '1_0' });
assert.equal(converted.success, true); assert.equal(converted.treeVersion, '1_0');
const convertedProbe = await forge('forgeTreeProbe');
assert.equal(convertedProbe.treeVersion, '1_0');
const convertedExport = (await request('exportBuild')).data.code;
assert.equal((convertedExport.match(/<Spec /g) || []).length, 2, 'The original 0.5 tree set is kept');
writeFileSync(resolve(root, 'build/tree-convert-before.xml'), refExport);
writeFileSync(resolve(root, 'build/tree-convert-after.xml'), convertedExport);
const toolchain = JSON.parse(readFileSync(resolve(root, '.tools/toolchain.json'), 'utf8'));
print(execFileSync(resolve(toolchain.java, 'java.exe'), ['-Xmx64m', '-cp', resolve(root, 'build/jvm-tests'), 'com.forge.builds.TreeVersionMergeTest', 'tests/fixtures/reference.xml', 'build/tree-convert-before.xml', 'build/tree-convert-after.xml', 'build/tree-convert-merged.xml'], { cwd: root, encoding: 'utf8' }).trim());
const merged = readFileSync(resolve(root, 'build/tree-convert-merged.xml'), 'utf8');
assert.equal((await request('loadBuild', { xml: merged })).success, true, 'Native-merged converted build loads');
assert.equal((await forge('forgeTreeProbe')).treeVersion, '1_0');
const backTo05 = merged.replace(/<Tree activeSpec="2"/, '<Tree activeSpec="1"');
assert.notEqual(backTo05, merged, 'Merged build records the new set as active');
await request('loadBuild', { xml: backTo05 });
assert.equal((await forge('forgeTreeProbe')).treeVersion, '0_5', 'Switching sets returns to the 0.5 tree');
assert.equal((await request('getStats')).data.Life, 1824, 'Returning to the 0.5 set restores 0.5 calculations');
await request('loadBuild', { xml: blank });
assert.equal((await forge('forgeConvertTree', { version: '0_5' })).treeVersion, '0_5', 'A new 1.0 build can be copied to the 0.5 tree');

const coverage = await forge('forgeParseCoverage');
assert.equal(warnings.length, 0, 'No Lua frame errors: ' + warnings.join('\n'));
mkdirSync(resolve(root, 'build'), { recursive: true });
const summary = { ascendancies: results, keystones: keystoneResults, indomitableWill, coverage };
writeFileSync(resolve(root, 'build/tree-1_0-verification.json'), JSON.stringify(summary, null, 2));
print(JSON.stringify(summary, null, 1));
print('PASS: 1.0 preview tree boots, Duelist/Shadow and ascendancies select, new keystones and ascendancy passives plan, exports reimport, 0.5 builds unchanged.');
