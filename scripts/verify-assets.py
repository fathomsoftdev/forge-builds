"""Check downloaded engine assets against the committed SHA-256 lock."""
import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'app/src/main/assets'
PATHS = {'lua-module':'wasm/lua.mjs', 'lua-wasm':'wasm/lua.wasm',
         'tree':'data/tree.json', 'pob-lua':'data/pob-lua.json',
         'pob-license':'licenses/PoB2-LICENSE.md', 'pob-lua-legacy':'data/pob-lua-legacy.json'}

def verify():
    lock = json.loads((ROOT / 'engine-assets.lock.json').read_text())
    for label, relative in PATHS.items():
        path = ASSETS / relative
        with path.open('rb') as stream:
            actual = hashlib.file_digest(stream, 'sha256').hexdigest()
        if actual != lock[label]['sha256'] or path.stat().st_size != lock[label]['bytes']:
            raise ValueError('Bundled engine asset differs from the pinned version: ' + label)
    print(f'PASS: all {len(PATHS)} engine assets match pinned SHA-256 hashes', flush=True)

if __name__ == '__main__':
    verify()
