// 1.0 PREVIEW: native 1.0 tree for the Android renderer. Source is PoB2's own
// src/TreeData/1_0/tree.lua inside the bundled pob-lua.json (PoB2 dev, which merged
// the 1.0 tree in PR #2699 from GGG's official poe2-skilltree-export). Same steps as
// the 0.5 tree: dkjson-encode in the app's WASM Lua (PoB Web's extract-tree.mjs),
// then PoB Web's upstream tree-processor.ts.
// Usage: node scripts/prepare-tree-1_0.mjs [--check]
import { readFileSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { stripTypeScriptTypes } from 'node:module';

const root = resolve(import.meta.dirname, '..');
const assets = resolve(root, 'app/src/main/assets');
const bundle = JSON.parse(readFileSync(resolve(assets, 'data/pob-lua.json'), 'utf8')).files;
const treeLua = bundle['src/TreeData/1_0/tree.lua'];
if (!treeLua) throw new Error('The bundled PoB2 has no 1_0 tree');
let dkjson = bundle['runtime/lua/dkjson.lua'];
if (!dkjson.includes('local concat = table.concat')) throw new Error('Bundled dkjson changed');
dkjson = dkjson.replace('local concat = table.concat', 'local concat = table.concat\nlocal sort = table.sort').replace(/table\.sort\(/g, 'sort(');

const { default: createModule } = await import(pathToFileURL(resolve(assets, 'wasm/lua.mjs')).href);
const Module = await createModule({ wasmBinary: readFileSync(resolve(assets, 'wasm/lua.wasm')), print() {}, printErr() {} });
const FS = Module.FS;
const exec = Module.cwrap('bridge_exec', 'string', ['string']);
Module.cwrap('bridge_init', 'number', [])();
try { FS.mkdir('/lua'); } catch {}
FS.writeFile('/lua/dkjson.lua', dkjson);
FS.writeFile('/tree.lua', treeLua);
const err = exec(`
package.path = "/lua/?.lua;" .. package.path
local tree = dofile("/tree.lua")
local f = io.open("/tree.json", "w") f:write(require("dkjson").encode(tree)) f:close()
`);
if (err) throw new Error(err);
const tree = JSON.parse(FS.readFile('/tree.json', { encoding: 'utf8' }));
if (!Array.isArray(tree.groups)) throw new Error('1.0 tree groups are not contiguous; the upstream processor cannot index them');
const processor = stripTypeScriptTypes(readFileSync(resolve(root, 'upstream/packages/web/src/components/PassiveTree/tree-processor.ts'), 'utf8'), { mode: 'transform' });
const { processTree } = await import('data:text/javascript;base64,' + Buffer.from(processor).toString('base64'));
const normalized = processTree(tree);
const native = JSON.stringify({ treeVersion: '1_0', preview: true, nodes: [...normalized.nodes.values()], connections: normalized.connections, classes: tree.classes, bounds: normalized.bounds });
const out = resolve(assets, 'data/native-tree-1_0.json');
if (process.argv.includes('--check')) {
  if (readFileSync(out, 'utf8') !== native) throw new Error('Stale native-tree-1_0.json; run node scripts/prepare-tree-1_0.mjs');
  console.log('PASS: native 1.0 tree matches the bundled PoB2 1_0 tree');
} else {
  writeFileSync(out, native);
  console.log('Prepared ' + normalized.nodes.size + ' native 1.0 passive nodes from PoB2 1_0 tree.lua');
}
