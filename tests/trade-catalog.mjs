import assert from 'node:assert/strict';
import {readFileSync,writeFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {execFileSync} from 'node:child_process';
const root=resolve(import.meta.dirname,'..');
const source=resolve(root,'app/src/main/assets/data/trade');
const get=name=>JSON.parse(readFileSync(resolve(source,name+'.json'),'utf8')).result;
const b=value=>Buffer.from(String(value),'utf8').toString('base64');
const records=[];const ids=new Set();
for(const group of get('stats'))for(const stat of group.entries){records.push(['S',b(stat.id),b(stat.text),b(group.id)]);ids.add(stat.id);}
for(const group of get('items'))for(const item of group.entries){records.push(['B',b(item.type)]);if(item.flags?.unique&&item.name)records.push(['U',b(item.name)]);}
for(const group of get('filters'))for(const filter of group.filters)for(const option of filter.option?.options||[]){if(option.id==null)continue;const kind=group.id==='status_filters'&&filter.id==='status'?'T':filter.id==='category'?'C':group.id==='trade_filters'&&filter.id==='price'?'P':null;if(kind)records.push([kind,b(option.id)]);}
for(const league of get('leagues'))if(league.realm==='poe2')records.push(['L',b(league.id)]);
const items=JSON.parse(readFileSync(resolve(root,'build/trade-items.json'),'utf8'));
for(const [index,item]of items.entries()){
  records.push(['I',b(item.name),b(item.baseName),b(item.rarity),b(item.category||'')]);
  for(const mod of item.modifiers)records.push(['M',index,b(mod.line),b(mod.kind),b(mod.group),String(mod.unsupported)]);
}
writeFileSync(resolve(root,'build/trade-fixtures.tsv'),records.map(row=>row.join('\t')).join('\n'));
const tc=JSON.parse(readFileSync(resolve(root,'.tools/toolchain.json'),'utf8'));
console.log(execFileSync(resolve(tc.java,'java.exe'),['-Xms8m','-Xmx96m','-XX:+UseSerialGC','-XX:ReservedCodeCacheSize=24m','-XX:CompressedClassSpaceSize=32m','-cp',resolve(root,'build/jvm-tests'),'com.forge.builds.TradeCatalogFixtureTest'],{cwd:root,encoding:'utf8'}).trim());
const queries=readFileSync(resolve(root,'build/trade-queries.tsv'),'utf8').trim().split('\n').map((row,index)=>{
  const [name,body,url]=row.split('\t').map(value=>Buffer.from(value,'base64').toString('utf8'));const query=JSON.parse(body),parsed=new URL(url);
  assert.equal(parsed.origin,'https://www.pathofexile.com');assert.equal(parsed.searchParams.get('q'),body);assert.equal(JSON.stringify(JSON.parse(parsed.searchParams.get('q'))),JSON.stringify(query));
  assert.equal(query.engine,'new');assert.equal(query.query.status.option,'available');assert.equal(query.sort.price,'asc');
  if(items[index].rarity==='RARE'||items[index].rarity==='MAGIC')assert.ok(!('name'in query.query),'Random rare/magic name leaked into the search');
  const selected=query.query.stats[0].filters;assert.equal(new Set(selected.map(filter=>filter.id)).size,selected.length);for(const filter of selected){assert.ok(ids.has(filter.id));if(filter.value.min!=null)assert.ok(Number.isFinite(filter.value.min));}
  return {name,url,query};
});
assert.equal(queries.length,items.length);assert.ok(queries.some(row=>row.query.query.stats[0].filters.length>0));assert.ok(queries.some(row=>row.query.query.name));
writeFileSync(resolve(root,'build/trade-query-verification.json'),JSON.stringify({items:items.length,officialStatIds:ids.size,queries,tests:['real-pob-metadata-to-native-query','current-official-stat-allowlists','rare-names-excluded','known-unique-name','json-uri-decoding','explicit-unmatched-ambiguity','official-fixed-origin']},null,2));
console.log('PASS: generated native item searches decode as valid official-schema JSON and preserve real item identities.');
