// Shared headless harness: the app's own engine assets (calc-worker.js + WASM Lua + bundled PoB2),
// the same way tests/tree-1_0.mjs boots them.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
export const root = resolve(import.meta.dirname, '..');
export const assets = resolve(root, 'app/src/main/assets');
export async function boot() {
  const print = console.log.bind(console);
  console.log = (...a) => { const t = a.join(' '); if (!t.includes("Image '") && !t.includes('missing node ') && !t.startsWith('[Lua]')) print(...a); };
  const pending = new Map(); let serial = 0;
  globalThis.self = { postMessage(m) { if (m.type === 'log') return; const j = pending.get(m._id); if (j) { pending.delete(m._id); j(m); } } };
  globalThis.fetch = async p => { const u = new URL(String(p), 'https://engine.forge.invalid/'); const f = resolve(assets, '.' + u.pathname); assert.ok(f.startsWith(assets)); return new Response(readFileSync(f), { headers: { 'Content-Type': u.pathname.endsWith('.wasm') ? 'application/wasm' : 'application/json' } }); };
  await import(pathToFileURL(resolve(assets, 'engine/calc-worker.js')).href);
  async function request(type, fields = {}) { const _id = String(++serial); const p = new Promise(r => pending.set(_id, r)); await self.onmessage({ data: { type, _id, ...fields } }); const r = await p; assert.ok(!r.error && r.type !== 'error' && !(r.data && r.data.error), JSON.stringify(r).slice(0, 400)); return r; }
  const forge = async (name, args) => (await request('forge', { name, args })).data;
  const lua = code => request('exec', { code });
  assert.equal((await request('init')).success, true, 'engine boots');
  return { request, forge, lua };
}
export const native10 = () => JSON.parse(readFileSync(resolve(assets, 'data/native-tree-1_0.json'), 'utf8'));
