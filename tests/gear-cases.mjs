import assert from 'node:assert/strict';
import {readFileSync,writeFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {execFileSync} from 'node:child_process';

/** Runs inside the existing single-process Lua/WASM harness. */
export async function verifyGear({request,root,reference}) {
  const response=await request('forge',{name:'forgeGearState',args:{}},true);
  assert.ok(!response.error&&response.data,'Gear metadata API must expose the live equipment before editing');
  const state=response.data;
  assert.ok(Array.isArray(state.slots)&&state.slots.some(slot=>slot.slotName==='Ring 1'),'Actual PoB slot names are available');
  assert.ok(Array.isArray(state.items)&&state.items.every(item=>Number.isInteger(item.itemId)&&item.iconName),'Equipped gear includes item IDs and offline icon identities');
  assert.ok(state.weaponSet===1||state.weaponSet===2,'Weapon-set state comes from PoB');
  assert.ok(state.slots.some(slot=>slot.group==='jewel'),'Allocated jewels are available alongside equipment');
  writeFileSync(resolve(root,'build/gear-state.json'),JSON.stringify(state,null,2));
  const call=async(name,args={},allowError=false)=>{
    const r=await request('forge',{name,args},true);
    if(!allowError)assert.ok(r.data&&!r.error&&!r.data.error,JSON.stringify(r));
    return r.data||r;
  };
  await request('exec',{code:'build.itemsTab.activeItemSet.useSecondWeaponSet=true'});
  const second=await call('forgeGearState');
  assert.ok(second.slots.some(slot=>slot.slotName==='Weapon 1 Swap')&&!second.slots.some(slot=>slot.slotName==='Weapon 1'),'Equipment uses the actual active weapon-set slots');
  await request('exec',{code:'build.itemsTab.activeItemSet.useSecondWeaponSet=false'});
  const originalRing=(await request('getSlotItems',{slotName:'Ring 1'})).data.find(item=>item.isEquipped);
  const unique=state.items.find(item=>item.rarity==='UNIQUE');
  const uniqueEditor=await call('forgeGearEditor',{itemId:unique.itemId,slotName:unique.slot});
  assert.equal(uniqueEditor.ranges.length,0,'Flat imported unique rolls must not gain fabricated ranges');
  assert.equal(uniqueEditor.variants.length,0,'Flat imported uniques must not gain unencoded database variants');
  const added=(await request('addCustomItem',{rawText:'Rarity: RARE\nForge Tier Preservation\nGold Ring\nItem Level: 80\nImplicits: 1\n15% increased Rarity of Items found\n{fractured}+100 to maximum Life\n+30% to Fire Resistance\n{custom}Forge untranslated modifier marker'})).data;
  assert.ok(added.success,'A plain imported rare is available for tier editing');
  await request('equipItem',{itemId:added.itemId,slotName:'Ring 1'});
  const args={itemId:added.itemId,slotName:'Ring 1'};
  const editor=await call('forgeGearEditor',args);
  const life=editor.modifiers.find(mod=>mod.line.includes('maximum Life'));
  assert.ok(life.choices.length>0,'Plain imported modifiers receive real source-backed family choices');
  assert.ok(!('tier' in life),'A template match must not invent an imported original tier');
  const family=life.choices.find(choice=>choice.tiers.some(tier=>tier.available));
  const tier=family.tiers.filter(tier=>tier.available).at(-1);
  assert.ok(tier.id&&tier.tier>0&&tier.minLine,'Choices expose actual mod IDs, native series tiers and bounds');
  const baseline=(await request('getStats')).data;
  const before=(await request('exportBuild')).data.code;
  const countBefore=(await request('getSlotItems',{slotName:'Ring 1'})).data.length;
  await request('exec',{code:'build.mainSocketGroup=9'});
  const preview=await call('forgeGearPreview',{...args,operation:{kind:'tier',lineIndex:life.index,familyId:family.id,modId:tier.id,roll:1}});
  assert.ok(preview.token&&preview.item.explicitMods.some(mod=>mod.line.includes('maximum Life')&&mod.fractured),'Tier replacement preserves the fractured line flag');
  assert.notEqual(preview.item.explicitMods.find(mod=>mod.line.includes('maximum Life')).line,life.line,'The candidate changes the actual life roll');
  for(const mod of editor.item.explicitMods.filter(mod=>!mod.line.includes('maximum Life'))){
    assert.ok(preview.item.explicitMods.some(next=>next.line===mod.line&&!!next.custom===!!mod.custom),'Unrelated/unknown explicit lines and flags survive');
  }
  assert.deepEqual(preview.item.implicitMods,editor.item.implicitMods,'Implicit lines survive targeted tier editing');
  assert.equal((await request('getSlotItems',{slotName:'Ring 1'})).data.length,countBefore,'Preview never leaves a library item behind');
  assert.equal((await request('getSlotItems',{slotName:'Ring 1'})).data.find(item=>item.isEquipped).itemId,added.itemId,'Preview never changes equipment');
  assert.equal((await request('getStats')).data.Life,baseline.Life,'Preview leaves live calculations unchanged');
  await request('exec',{code:"assert(build.mainSocketGroup==9 and not build.itemsTab.activeItemSet.useSecondWeaponSet, 'Preview changed main skill or weapon set')"});
  const sourceAfter=(await call('forgeGearEditor',args)).item.raw;
  assert.equal(sourceAfter,editor.item.raw,'Preview/cancel preserves original raw item data');
  writeFileSync(resolve(root,'build/gear-preview.json'),JSON.stringify(preview,null,2));
  const committed=await call('forgeGearApply',{token:preview.token});
  assert.ok(committed.success&&committed.itemId!==added.itemId,'Apply creates a separate planned copy');
  const savedItems=(await request('getSlotItems',{slotName:'Ring 1'})).data;
  assert.equal(savedItems.length,countBefore+1,'Only applying adds an item');
  assert.ok(savedItems.some(item=>item.itemId===added.itemId),'Original remains in the library');
  assert.equal(savedItems.find(item=>item.isEquipped).itemId,committed.itemId,'The reviewed copy is equipped');
  const changedStats=(await request('getStats')).data;
  assert.notEqual(changedStats.Life,baseline.Life,'Committed tier recalculates real build Life');
  const after=(await request('exportBuild')).data.code;
  writeFileSync(resolve(root,'build/gear-before.xml'),before);
  writeFileSync(resolve(root,'build/gear-after.xml'),after);
  const tc=JSON.parse(readFileSync(resolve(root,'.tools/toolchain.json'),'utf8'));
  console.log(execFileSync(resolve(tc.java,'java.exe'),['-Xms8m','-Xmx64m','-XX:+UseSerialGC','-XX:ReservedCodeCacheSize=24m','-XX:CompressedClassSpaceSize=32m','-cp',resolve(root,'build/jvm-tests'),'com.forge.builds.GearEngineRoundtripTest',String(added.itemId),String(committed.itemId)],{cwd:root,encoding:'utf8'}).trim());
  await request('loadBuild',{xml:readFileSync(resolve(root,'build/gear-preserved.xml'),'utf8')});
  assert.equal((await request('getStats')).data.Life,changedStats.Life,'The planned copy survives native XML merge and engine reimport');
  const copied=(await call('forgeGearEditor',{itemId:committed.itemId,slotName:'Ring 1'})).item;
  assert.ok(copied.raw.includes('Forge untranslated modifier marker')&&copied.explicitMods.some(mod=>mod.fractured),'Unknown lines and fractured flag survive saving/reimport');
  const expired=await call('forgeGearApply',{token:preview.token},true);
  assert.ok(expired.error,'Old draft tokens are rejected after a build reload');
  await request('loadBuild',{xml:before});
  assert.equal((await request('getStats')).data.Life,baseline.Life,'Restoring the before snapshot undoes actual calculations');
  assert.equal((await request('getSlotItems',{slotName:'Ring 1'})).data.length,countBefore,'Undo removes the planned copy');
  const stale=await call('forgeGearPreview',{...args,operation:{kind:'tier',lineIndex:life.index,familyId:family.id,modId:tier.id,roll:0}});
  await request('exec',{code:`build.itemsTab.items[${added.itemId}].explicitModLines[2].line='+31% to Fire Resistance';build.itemsTab.items[${added.itemId}]:BuildAndParseRaw()`});
  assert.ok((await call('forgeGearApply',{token:stale.token},true)).error,'Changed source data invalidates a preview before commit');
  await request('loadBuild',{xml:before});
  const displaced=await call('forgeGearPreview',{...args,operation:{kind:'tier',lineIndex:life.index,familyId:family.id,modId:tier.id,roll:0}});
  await request('equipItem',{itemId:originalRing.itemId,slotName:'Ring 1'});
  assert.ok((await call('forgeGearApply',{token:displaced.token},true)).error,'A changed target slot invalidates its draft');
  const low=(await request('addCustomItem',{rawText:'Rarity: RARE\nForge Low Level\nGold Ring\nItem Level: 1\n+10 to maximum Life'})).data;
  const lowArgs={itemId:low.itemId,slotName:'Ring 2'};
  const lowEditor=await call('forgeGearEditor',lowArgs);const lowMod=lowEditor.modifiers.find(mod=>mod.choices.length);
  const unavailableFamily=lowMod.choices.find(choice=>choice.tiers.some(tier=>!tier.available));
  const unavailable=unavailableFamily.tiers.find(tier=>!tier.available);
  assert.ok(unavailable.tier<unavailableFamily.tiers.filter(tier=>tier.available).at(-1).tier,'Item level filtering keeps the complete native tier ranks');
  assert.ok((await call('forgeGearPreview',{...lowArgs,operation:{kind:'tier',lineIndex:lowMod.index,familyId:unavailableFamily.id,modId:unavailable.id,roll:1}},true)).error,'A tier above the known item level is refused');
  const assignedRaw=editor.item.raw.replace('\nItem Level:','\nCrafted: true\nPrefix: {range:0.5}'+family.tiers[0].id+'\nItem Level:');
  const assigned=(await request('addCustomItem',{rawText:assignedRaw})).data;
  const assignedArgs={itemId:assigned.itemId,slotName:'Ring 2'};
  const assignedEditor=await call('forgeGearEditor',assignedArgs);const assignedLife=assignedEditor.modifiers.find(mod=>mod.line.includes('maximum Life'));
  const assignedFamily=assignedLife.choices.find(choice=>choice.tiers.some(entry=>entry.id===tier.id));
  const assignedPreview=await call('forgeGearPreview',{...assignedArgs,operation:{kind:'tier',lineIndex:assignedLife.index,familyId:assignedFamily.id,modId:tier.id,roll:1}});
  assert.ok(assignedPreview.item.raw.split('\n').some(line=>line.startsWith('Prefix:')&&line.endsWith(tier.id)),'A proven assigned affix ID/range follows its edited tier');
  const assignedCopy=await call('forgeGearApply',{token:assignedPreview.token});
  await request('exec',{code:`local found=false;for _,affix in ipairs(build.itemsTab.items[${assignedCopy.itemId}].prefixes) do if affix.modId==${JSON.stringify(tier.id)} and affix.range==1 then found=true end end;assert(found,'Saved crafted assignment reverted to its old tier')`});
  const ranged=(await request('addCustomItem',{rawText:'Rarity: RARE\nForge Encoded Range\nGold Ring\nItem Level: 80\n{range:0.5}+(50-100) to maximum Life\n+30% to Fire Resistance'})).data;
  const rangedArgs={itemId:ranged.itemId,slotName:'Ring 1'};
  const rangedEditor=await call('forgeGearEditor',rangedArgs);
  assert.equal(rangedEditor.ranges.length,1,'Only an actual encoded PoB range exposes a roll control');
  const rangedPreview=await call('forgeGearPreview',{...rangedArgs,operation:{kind:'range',lineIndex:rangedEditor.ranges[0].index,roll:1}});
  assert.ok(rangedPreview.item.explicitMods.some(mod=>mod.line==='+100 to maximum Life'),'Range preview uses the actual high roll');
  const variantItem=(await request('addCustomItem',{rawText:'Rarity: RARE\nForge Encoded Variants\nGold Ring\nItem Level: 80\nVariant: Lower life\nVariant: Higher life\nSelected Variant: 1\n{variant:1}+50 to maximum Life\n{variant:2}+100 to maximum Life'})).data;
  const variantArgs={itemId:variantItem.itemId,slotName:'Ring 1'};const variants=await call('forgeGearEditor',variantArgs);
  assert.equal(variants.variants.length,2,'Encoded variants are exposed without a database replacement');
  const variantPreview=await call('forgeGearPreview',{...variantArgs,operation:{kind:'variant',value:2}});
  assert.ok(variantPreview.item.explicitMods.some(mod=>mod.line==='+100 to maximum Life')&&!variantPreview.item.explicitMods.some(mod=>mod.line==='+50 to maximum Life'),'Variant preview uses PoB active-variant selection');
  await request('exec',{code:`function forgeMultiLineFixture(args)
    for _,item in pairs(build.itemsTab.items) do if item.rarity=='RARE' then
      for id,mod in pairs(item.affixes) do if #mod>1 and (mod.type=='Prefix' or mod.type=='Suffix') and item:GetModSpawnWeight(mod)>0 then
        local raw='Rarity: RARE\\nForge Adjacent Lines\\n'..item.baseName..'\\nItem Level: 100'
        for _,line in ipairs(mod) do raw=raw..'\\n'..itemLib.applyRange(line,.5,1) end
        return require('dkjson').encode({raw=raw,modId=id})
      end end
    end end
    return require('dkjson').encode({error='No native multi-line fixture was found'})
  end`});
  const multiFixture=await call('forgeMultiLineFixture');
  const multi=(await request('addCustomItem',{rawText:multiFixture.raw})).data;
  const multiArgs={itemId:multi.itemId,slotName:multi.validSlots[0]};const multiEditor=await call('forgeGearEditor',multiArgs);
  assert.ok(multiEditor.modifiers.every(mod=>mod.choices.every(choice=>choice.replaces.length===1&&choice.tiers.every(tier=>tier.id!==multiFixture.modId||!tier.available))),'Inferred hybrid spans cannot silently consume adjacent imported modifiers');
  await request('loadBuild',{xml:reference});
  const fresh=await call('forgeGearState');const boots=fresh.items.find(item=>item.slot==='Boots');
  const bootsEditor=await call('forgeGearEditor',{itemId:boots.itemId,slotName:boots.slot});
  assert.ok(bootsEditor.qualityEditable,'Quality follows actual base support');
  const quality=await call('forgeGearPreview',{itemId:boots.itemId,slotName:boots.slot,operation:{kind:'quality',value:(boots.quality||0)+1}});
  assert.deepEqual(quality.item.runeNames,boots.runeNames,'Augment identities survive cloning/editing');
  assert.deepEqual(quality.item.runeMods,boots.runeMods,'Augment effects survive cloning/editing');
  assert.equal((await request('getStats')).data.Life,1824,'Cancelled quality preview leaves reference Life intact');
  // Craft from a base: hold a slot, pick a base, fill prefixes and suffixes.
  const ringBases=(await call('forgeCraftBases',{slotName:'Ring 1'})).bases;
  assert.ok(ringBases.some(base=>base.name==='Gold Ring')&&ringBases.every(base=>base.subtitle.startsWith('Ring')),'Craft bases follow PoB slot rules');
  let craft=await call('forgeCraftStart',{slotName:'Ring 1',baseName:'Gold Ring',itemLevel:82});
  assert.equal(craft.prefixes.length,3,'A crafted rare has three prefix slots');assert.equal(craft.suffixes.length,3,'A crafted rare has three suffix slots');
  assert.ok(craft.item.implicitMods.length>0&&craft.item.explicitMods.length===0,'A new craft keeps the base implicit and starts empty');
  const prefixChoices=await call('forgeCraftChoices',{token:craft.token,kind:'Prefix',index:1});
  const lifeSeries=prefixChoices.families.find(family=>/maximum Life/.test(family.label)&&!/Mana|Armour|Evasion|Energy/.test(family.label));
  assert.ok(lifeSeries&&lifeSeries.tiers.length>3,'PoB life prefix series is offered');
  assert.equal(lifeSeries.tiers.at(-1).tier,1,'Tiers run lowest first, T1 last');
  assert.ok(lifeSeries.tiers.every((tier,i,all)=>i===0||all[i-1].requiredLevel<=tier.requiredLevel),'Tier order follows item level');
  const topLife=lifeSeries.tiers.filter(tier=>tier.available).at(-1);
  craft=await call('forgeCraftSet',{token:craft.token,kind:'Prefix',index:1,modId:topLife.id,roll:1});
  assert.equal(craft.prefixes[0].modId,topLife.id,'The chosen prefix is assigned');
  assert.ok(craft.item.explicitMods.some(mod=>mod.line.includes('maximum Life')),'PoB Craft() writes the modifier line');
  assert.ok((await call('forgeCraftSet',{token:craft.token,kind:'Prefix',index:2,modId:topLife.id,roll:1},true)).error,'The same modifier family cannot fill two slots');
  const secondChoices=await call('forgeCraftChoices',{token:craft.token,kind:'Prefix',index:2});
  assert.ok(!secondChoices.families.some(family=>family.id===lifeSeries.id),'Other slots hide a family already on the item');
  const suffixChoices=await call('forgeCraftChoices',{token:craft.token,kind:'Suffix',index:1});
  const fire=suffixChoices.families.find(family=>/Fire Resistance/.test(family.label)&&!/Cold|Lightning|Chaos/.test(family.label));
  craft=await call('forgeCraftSet',{token:craft.token,kind:'Suffix',index:1,modId:fire.tiers.filter(tier=>tier.available).at(-1).id,roll:.5});
  assert.ok(craft.item.explicitMods.some(mod=>mod.line.includes('Fire Resistance')),'Suffix lands on the item');
  const cleared=await call('forgeCraftSet',{token:craft.token,kind:'Suffix',index:1,modId:'None'});
  assert.ok(!cleared.item.explicitMods.some(mod=>mod.line.includes('Fire Resistance')),'Clearing a slot removes its modifier');
  let lowCraft=await call('forgeCraftStart',{slotName:'Ring 1',baseName:'Gold Ring',itemLevel:1});
  const lowLife=(await call('forgeCraftChoices',{token:lowCraft.token,kind:'Prefix',index:1})).families.find(family=>family.id===lifeSeries.id);
  assert.ok((await call('forgeCraftSet',{token:lowCraft.token,kind:'Prefix',index:1,modId:lowLife.tiers.at(-1).id,roll:1},true)).error,'Item level gates high tiers');
  lowCraft=await call('forgeCraftSet',{token:lowCraft.token,itemLevel:82});
  assert.equal(lowCraft.itemLevel,82,'Item level can be raised');
  const lifeBefore=(await request('getStats')).data.Life;
  const craftPreview=await call('forgeCraftPreview',{token:craft.token});
  assert.ok(craftPreview.deltas,'Craft preview compares against the equipped item');
  assert.equal((await request('getStats')).data.Life,lifeBefore,'Craft preview leaves live calculations unchanged');
  const crafted=await call('forgeCraftApply',{token:craft.token});
  assert.equal((await request('getSlotItems',{slotName:'Ring 1'})).data.find(item=>item.isEquipped).itemId,crafted.itemId,'The crafted item is equipped');
  assert.ok((await call('forgeCraftApply',{token:craft.token},true)).error,'A used craft token cannot be applied twice');
  await request('loadBuild',{xml:reference});
  const proof={tests:['gear-real-metadata','active-weapon-set-slots','plain-imported-tier-family','no-invented-current-tier','tier-item-level-gate','targeted-mod-preservation','fractured-flag-preservation','implicit-augment-preservation','nonmutating-preview-cancel','reviewed-copy-original-kept','tier-real-recalculation','native-gear-export-merge-reimport','gear-undo','stale-source-slot-load-rejection','flat-unique-no-invented-ranges','crafted-affix-assignment-follows-tier','encoded-range-roll','encoded-variant-selection','no-inferred-neighbour-consumption','craft-from-base'],sourceItemId:added.itemId,copyItemId:committed.itemId,beforeLife:baseline.Life,afterLife:changedStats.Life,tier:tier.label};
  writeFileSync(resolve(root,'build/gear-verification.json'),JSON.stringify(proof,null,2));
  console.log('PASS: gear metadata uses actual equipment and slot identities.');
  console.log('PASS: tier previews preserve imports; reviewed copies recalculate, save, undo and reject stale contexts.');
  return proof;
}
