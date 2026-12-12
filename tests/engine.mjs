import assert from 'node:assert/strict';
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { inflateSync } from 'node:zlib';
import { execFileSync } from 'node:child_process';
const root=resolve(import.meta.dirname,'..');
const javaTestFlags=['-Xms8m','-Xmx64m','-XX:+UseSerialGC','-XX:ReservedCodeCacheSize=24m','-XX:CompressedClassSpaceSize=32m'];
const warningMessages=[];
const print=console.log.bind(console);
console.log=(...args)=>{const text=args.join(' ');if(text.includes('PoB warning:')||text.includes('OnFrame error'))warningMessages.push(text);if(!text.includes("Image '")&&!text.includes('missing node '))print(...args);};
const assets=resolve(root,'app/src/main/assets');
const pending=new Map(); let serial=0;
globalThis.self={postMessage(message){
  if(message.type==='log') { console.log('[engine] '+message.message);return; }
  const job=pending.get(message._id);
  if(job){pending.delete(message._id);job.resolve(message);}
}};
globalThis.fetch=async path=>{
  const url=new URL(String(path),'https://engine.forge.invalid/');
  const file=resolve(assets,'.'+url.pathname);
  assert.ok(file.startsWith(assets));
  const data=readFileSync(file);
  return new Response(data,{headers:{'Content-Type':url.pathname.endsWith('.wasm')?'application/wasm':'application/json'}});
};
await import(pathToFileURL(resolve(assets,'engine/calc-worker.js')).href);
async function request(type,fields={},allowError=false){
  const _id=String(++serial);
  const p=new Promise((resolve,reject)=>pending.set(_id,{resolve,reject}));
  await self.onmessage({data:{type,_id,...fields}});
  const r=await p; if(!allowError)assert.ok(!r.error&&r.type!=='error',JSON.stringify(r));return r;
}
const init=await request('init');assert.equal(init.success,true,'PoB must boot from bundled local assets');
await request('exec',{code:"assert(string.format('= %d', math.huge) == '= inf')"});
let exp=await request('exportBuild');
console.log('Export response:',JSON.stringify(exp).slice(0,500));
const raw=exp.data.code;
const xml=raw.trim().startsWith('<')?raw:inflateSync(Buffer.from(raw.replace(/-/g,'+').replace(/_/g,'/'),'base64')).toString();
mkdirSync(resolve(root,'build'),{recursive:true});
writeFileSync(resolve(root,'build/blank.xml'),xml);
const loaded=await request('loadBuild',{xml});assert.equal(loaded.success,true);
for(const invalid of [xml.replace('targetVersion="0_1"','targetVersion="0_99"'),xml.replaceAll('PathOfBuilding2','PathOfBuilding')]){
  const rejected=await request('loadBuild',{xml:invalid},true);
  assert.ok(rejected.error&&!rejected.success,'Unsupported input is refused before replacing the engine build');
}
assert.ok((await request('getStats')).data.Life>0,'Invalid imports leave the previous build usable');
await request('exec',{code:'build.itemsTab.activeItemSet.useSecondWeaponSet = true'});
await request('getSkills');
await request('exec',{code:"assert(build.itemsTab.activeItemSet.useSecondWeaponSet == true, 'Reading skills changed the selected weapon set')"});
await request('loadBuild',{xml});
if(process.argv.includes('--read-only-skills')){
  console.log('PASS: reading skill data preserves the selected weapon set.');
  process.exit(0);
}
const reference=readFileSync(resolve(root,'tests/fixtures/reference.xml'),'utf8');
const referenceLoaded=await request('loadBuild',{xml:reference,ruleset:process.argv.includes('--launch-rules')?'launch':'legacy'});assert.equal(referenceLoaded.success,true,'Forbidden Rites character must load');
if(process.argv.includes('--trade-check')){
  const {verifyTrade}=await import('./trade-cases.mjs');
  await verifyTrade({request,root,reference});
  process.exit(0);
}
if(process.argv.includes('--gear-check')){
  const {verifyGear}=await import('./gear-cases.mjs');
  await verifyGear({request,root,reference});
  process.exit(0);
}
if(process.argv.includes('--gear-inspect')){
  await request('exec',{code:`function forgeInspectGear(arg)
    local result={items={}}; local count=0
    for id,item in pairs(build.itemsTab.items) do
      if count<12 then
        local function affixes(list) local out={} for i,v in ipairs(list or {}) do out[#out+1]={modId=v.modId,range=v.range} end return out end
        local mods={}; for i,v in ipairs(item.explicitModLines or {}) do if i<=3 then local keys={} for k,x in pairs(v) do keys[#keys+1]=tostring(k)..':'..type(x) end table.sort(keys);mods[#mods+1]={line=v.line,keys=keys} end end
        local affixCount=0;for _ in pairs(item.affixes or {}) do affixCount=affixCount+1 end
        result.items[#result.items+1]={id=id,title=item.title,baseName=item.baseName,type=item.type,rarity=item.rarity,itemLevel=item.itemLevel,affixCount=affixCount,prefixes=affixes(item.prefixes),suffixes=affixes(item.suffixes),mods=mods,variantList=item.variantList,variant=item.variant,hasBuildRaw=type(item.BuildRaw),hasBuildAndParseRaw=type(item.BuildAndParseRaw)};count=count+1
      end
    end
    return require('dkjson').encode(result)
  end`});
  const info=await request('forge',{name:'forgeInspectGear'});writeFileSync(resolve(root,'build/gear-inspection.json'),JSON.stringify(info.data,null,2));console.log(JSON.stringify(info.data));process.exit(0);
}
assert.ok(referenceLoaded.allocatedNodes.length>20,'Real reference passive tree is imported');
await request('exec',{code:'build.mainSocketGroup=2; build.itemsTab.activeItemSet.useSecondWeaponSet=true'});
await request('toggleGem',{groupIndex:1,gemIndex:1,enabled:false});
await request('exec',{code:"assert(build.mainSocketGroup==2 and build.itemsTab.activeItemSet.useSecondWeaponSet==true, 'Editing a gem changed main skill or weapon set')"});
if(process.argv.includes('--gem-selection')){
  console.log('PASS: editing a gem preserves main skill and weapon set.');process.exit(0);
}
await request('loadBuild',{xml:reference});
for(const type of ['getStats','getSkills','getDefence','getItems','getGems','getConfigOptions','getCalcDisplay']){
  const r=await request(type);assert.ok(r.data!==undefined,type+' returns actual engine data');
  writeFileSync(resolve(root,'build',type+'.json'),JSON.stringify(r.data,null,2));
  console.log(type,JSON.stringify(r.data).slice(0,400));
}
const initialStats=(await request('getStats')).data;
assert.equal(initialStats.Life,1824,'Reference life matches poe.ninja');
assert.equal(initialStats.EnergyShield,4023,'Reference ES matches poe.ninja');
assert.equal(initialStats.Armour,20973,'Reference armour matches poe.ninja');
writeFileSync(resolve(root,'build/engine-reference-export.xml'),(await request('exportBuild')).data.code);
const toolchain=JSON.parse(readFileSync(resolve(root,'.tools/toolchain.json'),'utf8'));
console.log(execFileSync(resolve(toolchain.java,'java.exe'),[...javaTestFlags,'-cp',resolve(root,'build/jvm-tests'),'com.forge.builds.BuildEngineRoundtripTest'],{cwd:root,encoding:'utf8'}).trim());
await request('loadBuild',{xml:readFileSync(resolve(root,'build/native-preserved.xml'),'utf8')});
assert.equal((await request('getStats')).data.Life,initialStats.Life,'Native preserved XML reimports without changing life');
assert.equal((await request('getGems')).data.length,(await request('getSkills')).data.groups.length,'Native normalization keeps real skill groups consistent');
const config=(await request('getConfigOptions')).data;
const penalty=config.sections.flatMap(s=>s.options).find(o=>o.label.includes('Elemental Resistance penalty'));
assert.ok(penalty,'Full configuration metadata is exposed');
const defenceBefore=(await request('getDefence')).data;
const changedPenalty=penalty.value===0?-60:0;
await request('setConfig',{var:penalty.var,value:changedPenalty});
const defenceAfter=(await request('getDefence')).data;
assert.equal(defenceAfter.FireResistTotal-defenceBefore.FireResistTotal,changedPenalty-penalty.value,'Configuration changes affect real calculations');
await request('setConfig',{var:penalty.var,value:penalty.value});
const gems=(await request('getGems')).data;
assert.ok(gems.flatMap(group=>group.gems).filter(gem=>gem.isSupport).every(gem=>typeof gem.compatible==='boolean'),'Gem sockets need support compatibility from the actual PoB helper');
if(process.argv.includes('--gem-socket-metadata')){console.log('PASS: support socket compatibility metadata');process.exit(0);}
const purity=gems.find(g=>g.gems.some(gem=>gem.name==='Purity of Ice'));
const purityGem=purity.gems.find(gem=>gem.name==='Purity of Ice');
assert.equal(purityGem.baseLevel,18,'Gem editor must expose the actual editable base level');
assert.equal(purityGem.baseQuality,0,'Gem editor must expose the actual editable base quality');
assert.ok(purityGem.availableLevels.includes(1)&&purityGem.availableLevels.includes(18),'Level choices come from the gem effect data');
const support=gems.flatMap(g=>g.gems).find(gem=>gem.isSupport);
assert.deepEqual(support.availableLevels,[1],'Fixed-level supports expose their actual single level');
assert.ok(gems.flatMap(g=>g.gems).every(gem=>Number.isInteger(gem.baseLevel)&&Number.isInteger(gem.baseQuality)),'Every gem provides editable base values');
// 1.0 PREVIEW (PoB2 dev): PoB folds the user's group for an item/tree-granted skill into the
// granted group, so Purity of Ice (granted by Entropy Crusher) now sits in the Item: group.
const ordinary=gems.find(g=>!g.source).gems[0];
assert.equal(ordinary.editable,true,'An ordinary gem is editable');
const itemGroup=gems.find(g=>g.source.startsWith('Item:')&&g.gems.some(gem=>gem.name==='Purity of Ice'));
assert.ok(itemGroup,'Generated group ownership is exposed to the native UI');
const granted=itemGroup.gems[0];
assert.equal(granted.name,'Purity of Ice');
assert.equal(granted.editable,false,'An item-granted skill must not expose a base editor that PoB will overwrite');
assert.ok(granted.sourceDescription.includes('equipment'),'Generated skill explains which source controls its level');
assert.ok(itemGroup.gems.slice(1).every(gem=>gem.editable),'The user\'s supports in a granted group stay editable');
assert.equal(gems.find(g=>g.source.startsWith('Tree:')).gems[0].editable,false,'A passive-granted skill also follows its granting source');
const at=(groups,group,index)=>groups.find(g=>g.index===group).gems.find(gem=>gem.index===index);
const beforeFrom=at(gems,4,2),beforeTo=at(gems,5,3);
await request('loadBuild',{xml:readFileSync(resolve(root,'build/native-gem-transfer.xml'),'utf8')});
let transferred=(await request('getGems')).data;
assert.equal(at(transferred,4,2).name,beforeTo.name,'Native swap loads the destination support in the original socket');
assert.equal(at(transferred,5,3).name,beforeFrom.name,'Native swap carries the source support to the destination socket');
assert.equal(at(transferred,5,3).baseLevel,beforeFrom.baseLevel,'Transferred level is retained by PoB');
assert.equal(at(transferred,5,3).baseQuality,beforeFrom.baseQuality,'Transferred quality is retained by PoB');
const mainBeforeTransfer=JSON.parse(readFileSync(resolve(root,'build/getSkills.json'),'utf8')).mainSocketGroup;
assert.ok(Number.isInteger(mainBeforeTransfer),'The selection comparison uses a real main-group index');
assert.equal((await request('getSkills')).data.mainSocketGroup,mainBeforeTransfer,'Support transfers retain the selected main skill group');
writeFileSync(resolve(root,'build/engine-transfer-export.xml'),(await request('exportBuild')).data.code);
console.log(execFileSync(resolve(toolchain.java,'java.exe'),[...javaTestFlags,'-cp',resolve(root,'build/jvm-tests'),'com.forge.builds.BuildEngineRoundtripTest','build/native-gem-transfer.xml','build/engine-transfer-export.xml','build/native-transfer-preserved.xml'],{cwd:root,encoding:'utf8'}).trim());
await request('loadBuild',{xml:readFileSync(resolve(root,'build/native-transfer-preserved.xml'),'utf8')});
transferred=(await request('getGems')).data;
assert.equal(at(transferred,5,3).name,beforeFrom.name,'Transferred positions survive actual export/native merge/reimport');
await request('loadBuild',{xml:readFileSync(resolve(root,'build/native-gem-transfer-before.xml'),'utf8')});
const undone=(await request('getGems')).data;
assert.equal(at(undone,4,2).name,beforeFrom.name,'Undo snapshot restores the first support');
assert.equal(at(undone,5,3).name,beforeTo.name,'Undo snapshot restores the second support');
assert.equal((await request('getStats')).data.Life,initialStats.Life,'Undo restores original reference calculations');
await request('loadBuild',{xml:reference});
await request('loadBuild',{xml:readFileSync(resolve(root,'build/native-gem-levels.xml'),'utf8')});
const levelEditedGems=(await request('getGems')).data;
const levelEditedPurity=levelEditedGems.find(g=>g.index===purity.index).gems.find(gem=>gem.index===purityGem.index);
assert.equal(levelEditedPurity.baseLevel,10,'Typed native base level reaches PoB');
assert.equal(levelEditedPurity.baseQuality,12,'Typed native quality reaches PoB');
assert.equal(levelEditedPurity.level-purityGem.level,10-purityGem.baseLevel,'Effective level is recalculated with the existing bonuses');
const levelEditedStats=(await request('getStats')).data;
const levelEditedExport=(await request('exportBuild')).data.code;
await request('loadBuild',{xml:levelEditedExport});
const savedPurity=(await request('getGems')).data.find(g=>g.index===purity.index).gems.find(gem=>gem.index===purityGem.index);
assert.equal(savedPurity.baseLevel,10,'Gem level survives export and reimport');
assert.equal(savedPurity.baseQuality,12,'Gem quality survives export and reimport');
assert.equal((await request('getStats')).data.Armour,levelEditedStats.Armour,'Changed gem calculations survive export and reimport');
await request('loadBuild',{xml:readFileSync(resolve(root,'build/native-gem-damage-high.xml'),'utf8')});
const highDps=(await request('getStats')).data.CombinedDPS;
await request('loadBuild',{xml:readFileSync(resolve(root,'build/native-gem-damage-low.xml'),'utf8')});
const lowDps=(await request('getStats')).data.CombinedDPS;
assert.ok(highDps>lowDps&&lowDps>0,'Native base gem level changes recalculate actual spell damage');
await request('loadBuild',{xml:(await request('exportBuild')).data.code});
assert.equal((await request('getStats')).data.CombinedDPS,lowDps,'Changed spell damage survives saving and reimporting');
await request('loadBuild',{xml:reference});
// 1.0 PREVIEW (PoB2 dev): PoB keeps granted skills enabled, so toggle a user group's gem.
const group=gems.find(g=>!g.source&&g.gems.length>0);const enabled=group.gems[0].enabled;
await request('toggleGem',{groupIndex:group.index,gemIndex:1,enabled:!enabled});
assert.equal((await request('getGems')).data.find(g=>g.index===group.index).gems[0].enabled,!enabled);
await request('toggleGem',{groupIndex:group.index,gemIndex:1,enabled});
const catalog=(await request('forge',{name:'forgeGemCatalog'})).data;
assert.ok(catalog.length>200,'Actual PoB gem catalogue is bundled');
assert.ok(catalog.every(g=>g.gameId),'Native gem creation uses actual serialized game IDs');
const nativeEdited=readFileSync(resolve(root,'build/native-gem-edit.xml'),'utf8');
// 1.0 PREVIEW (PoB2 dev): the fixture also re-levels group 1 (a tree-granted skill), which
// changes how PoB folds granted groups, so compare with the same XML minus the added group.
const addedAt=nativeEdited.lastIndexOf('<Skill ');assert.ok(addedAt>0);
await request('loadBuild',{xml:nativeEdited.slice(0,addedAt)+nativeEdited.slice(nativeEdited.indexOf('</Skill>',addedAt)+'</Skill>'.length)});
const groupCount=(await request('getGems')).data.length;
await request('loadBuild',{xml:nativeEdited});
assert.equal((await request('getGems')).data.length,groupCount+1,'A group created by native Java XML editing loads as a real PoB skill group');
await request('exec',{code:"assert(build.skillsTab.socketGroupList[1].gemList[1].level == 19 and build.skillsTab.socketGroupList[1].gemList[1].quality == 10, 'Native base level/quality edits did not load'); local groups=build.skillsTab.socketGroupList; assert(groups[#groups].gemList[1].gemId == groups[1].gemList[1].gemId, 'Native-created gem resolved to a different identity')"});
await request('loadBuild',{xml:reference});
const nodeSet=new Set(referenceLoaded.allocatedNodes);
const tree=JSON.parse(readFileSync(resolve(assets,'data/tree.json'),'utf8'));
const adjacent=Object.values(tree.nodes).find(n=>n.skill&&!nodeSet.has(n.skill)&&n.stats?.length&&!n.ascendancyName&&!n.isOnlyImage&&n.connections?.some(c=>nodeSet.has(c.id)));
assert.ok(adjacent,'Reference has an adjacent passive to test');
const allocation=await request('allocNode',{nodeId:adjacent.skill});
assert.equal(allocation.data.success,true);assert.ok(allocation.data.allocatedNodes.includes(adjacent.skill));
const refunded=await request('deallocNode',{nodeId:adjacent.skill});
assert.equal(refunded.data.success,true);assert.ok(!refunded.data.allocatedNodes.includes(adjacent.skill));
const ringItems=(await request('getSlotItems',{slotName:'Ring 1'})).data;
const originalRing=ringItems.find(i=>i.isEquipped);assert.ok(originalRing,'Reference ring exists');
const bootsBefore=(await request('getSlotItems',{slotName:'Boots'})).data.find(i=>i.isEquipped);
const incompatible=await request('equipItem',{itemId:originalRing.itemId,slotName:'Boots'},true);
assert.ok(incompatible.error,'Incompatible equipment is rejected');
assert.equal((await request('getSlotItems',{slotName:'Boots'})).data.find(i=>i.isEquipped)?.itemId,bootsBefore?.itemId,'Rejected equip leaves the existing equipment intact');
const added=await request('addCustomItem',{rawText:'Rarity: RARE\nParity Test\nGold Ring\nItem Level: 80\n+100 to maximum Life\n+30% to Fire Resistance'});
assert.equal(added.data.success,true,JSON.stringify(added));
assert.ok(added.data.validSlots.includes('Ring 1')&&added.data.validSlots.includes('Ring 2')&&!added.data.validSlots.includes('Boots'),'Item slots come from actual PoB compatibility checks');
await request('equipItem',{itemId:added.data.itemId,slotName:'Ring 1'});
assert.ok((await request('getItems')).data.items.some(i=>i.slot==='Ring 1'&&i.name==='Parity Test'));
await request('equipItem',{itemId:originalRing.itemId,slotName:'Ring 1'});
const exported=(await request('exportBuild')).data.code;
const restored=await request('loadBuild',{xml:exported});assert.equal(restored.success,true);
const finalStats=(await request('getStats')).data;
assert.equal(finalStats.Life,initialStats.Life,'Import/edit/export/reimport retains reference life');
assert.equal(finalStats.EnergyShield,initialStats.EnergyShield,'Reference ES survives roundtrip');
const {verifyGear}=await import('./gear-cases.mjs');
const gear=await verifyGear({request,root,reference});
const {verifyTrade}=await import('./trade-cases.mjs');
const trade=await verifyTrade({request,root,reference});
assert.equal(warningMessages.length,0,'Reference must calculate without Lua frame errors: '+warningMessages.join('\n'));
writeFileSync(resolve(root,'build/engine-verification.json'),JSON.stringify({reference:JSON.parse(readFileSync(resolve(root,'tests/fixtures/reference-receipt.json'),'utf8')),initialStats,finalStats,gems:catalog.length,gemLevels:{baseBefore:purityGem.baseLevel,baseAfter:savedPurity.baseLevel,qualityAfter:savedPurity.baseQuality,fireballLevel20Dps:highDps,fireballLevel10Dps:lowDps},gemTransfer:{from:beforeFrom.name,to:beforeTo.name,mainGroup:mainBeforeTransfer,unknownMetadataPreserved:true,undoRestored:true},gear,trade,tests:['local-boot','reference-import','published-stat-comparison','configuration-recalculation','gem-base-effective-metadata','gem-source-ownership','gem-support-compatibility','native-gem-whole-node-transfer','native-transfer-export-merge-reimport','gem-transfer-undo','native-gem-level-quality-export-reimport','native-gem-level-damage-recalculation','gem-toggle','passive-allocation-refund','custom-item-equip-restore','export-reimport',...gear.tests,...trade.tests],warnings:warningMessages},null,2));
console.log('PASS: real Forbidden Rites build imports, recalculates configuration/gems/tree/items, exports and reimports with matching reference statistics.');
