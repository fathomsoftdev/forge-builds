import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {boot,root} from './harness.mjs';
const {request}=await boot();
const xml=readFileSync(resolve(root,'tests/fixtures/gas-arrow-launch-guard.xml'),'utf8');
assert.equal((await request('loadBuild',{xml})).success,true);
assert.equal((await request('switchSkillPart',{partIndex:3})).data.selectedPart,3);
const canon=d=>({...d,_allocatedNodes:[...(d._allocatedNodes??[])].sort((a,b)=>a-b)});
const before=canon((await request('getStats')).data);
for(const partIndex of [4,0,-1,1.5,'3',null]){
 await assert.rejects(request('switchSkillPart',{partIndex}),/not available|missing partIndex/);
 assert.deepEqual(canon((await request('getStats')).data),before);
 const code=(await request('exportBuild')).data.code;
 assert.equal((await request('loadBuild',{xml:code})).success,true);
}
assert.equal((await request('switchSkillPart',{partIndex:3})).data.selectedPart,3);
console.log('PASS: six invalid skill parts rejected; valid selections and save/reopen preserved.');
