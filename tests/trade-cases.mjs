import assert from 'node:assert/strict';
import {writeFileSync} from 'node:fs';
import {resolve} from 'node:path';

export async function verifyTrade({request,root,reference}){
  const slots=(await request('getSlotItems',{slotName:'Ring 1'})).data;
  const ring=slots.find(item=>item.isEquipped);
  const response=await request('forge',{name:'forgeTradeItemMetadata',args:{itemId:ring.itemId,slotName:'Ring 1'}},true);
  assert.ok(response.data&&!response.error&&!response.data.error&&Array.isArray(response.data.modifiers),'Trade metadata must expose actual item modifiers before generating a search');
  const metadata=response.data;
  assert.equal(metadata.itemId,ring.itemId);
  assert.equal(metadata.category,'accessory.ring','Trade category comes from the PoB source helper');
  assert.equal(metadata.name,ring.name,'Unique identity is retained for catalogue validation');
  const before=(await request('getStats')).data;
  const beforeXml=(await request('exportBuild')).data.code;
  const state=(await request('forge',{name:'forgeGearState'})).data;
  const records=[];
  for(const item of state.items){
    const r=await request('forge',{name:'forgeTradeItemMetadata',args:{itemId:item.itemId,slotName:item.slot}});
    assert.ok(!r.data.error&&Array.isArray(r.data.modifiers),JSON.stringify(r));records.push(r.data);
  }
  assert.ok(records.some(item=>item.rarity==='RARE'&&item.modifiers.some(mod=>mod.kind==='explicit')),'Ordinary rare modifiers are available');
  assert.ok(records.some(item=>item.modifiers.some(mod=>mod.kind==='rune')),'Augments remain a separate trade-stat source');
  assert.ok(records.some(item=>item.modifiers.some(mod=>mod.kind==='enchant')),'Enchantments remain separate from explicit modifiers');
  assert.equal((await request('getStats')).data.Life,before.Life,'Preparing searches never recalculates a different build');
  assert.equal((await request('exportBuild')).data.code,beforeXml,'Search preparation leaves saved engine XML unchanged');
  const wrong=await request('forge',{name:'forgeTradeItemMetadata',args:{itemId:ring.itemId,slotName:'Boots'}},true);
  assert.ok(wrong.data?.error||wrong.error,'A stale/wrong item slot is rejected');
  await request('exec',{code:"assert(build.mainSocketGroup and not build.itemsTab.activeItemSet.useSecondWeaponSet, 'Search changed weapon set')"});
  const proof={tests:['trade-real-item-identity','trade-native-category','trade-modifier-source-categories','trade-rare-unique-metadata','trade-read-only-xml-and-stats','trade-stale-slot-rejection'],referenceItems:records.length};
  writeFileSync(resolve(root,'build/trade-items.json'),JSON.stringify(records,null,2));
  writeFileSync(resolve(root,'build/trade-verification.json'),JSON.stringify(proof,null,2));
  console.log('PASS: real item-to-trade metadata preserves build XML and distinguishes modifier sources.');
  return proof;
}
