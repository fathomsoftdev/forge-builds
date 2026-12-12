import hashlib,json,pathlib,re,subprocess,sys,tarfile,tempfile
base,archive,out=map(pathlib.Path,sys.argv[1:])
def sh(p):
 with p.open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()
root=pathlib.Path(__file__).resolve().parent.parent
pin=json.loads((root/'pob-dev.lock.json').read_text(encoding='utf-8'))['launchExport']
sealed=pin['baselineBundleSha256']
assert sh(base)==sealed,'not the exact Preview 13 calculator bundle'
assert sh(archive)==pin['archiveSha256'],'not the tested upstream archive'
here=pathlib.Path(__file__).resolve().parent.parent/'engine'/'launch-data'
f=json.loads(base.read_text(encoding='utf-8'))
wanted={p for p in json.loads((here/'changed-files.json').read_text(encoding='utf-8')) if p.startswith('src/Data/') and p.endswith('.lua')}
seen=set()
with tarfile.open(archive,mode='r|gz') as t:
 for m in t:
  if not m.isfile():continue
  rev,path=m.name.split('/',1)
  assert rev.endswith(pin['commit'])
  if path in wanted:
   f['files'][path]=t.extractfile(m).read().decode('utf-8-sig');seen.add(path)
  if seen==wanted:break
assert len(seen)==466 and seen==wanted,'upstream Lua incomplete'
# The exporter cached pre-adapter wording. Let the existing Forge 1.0 parser
# handle exactly the stat families that it overrides; retain all other rows.
cache='src/Data/ModCache.lua'
patterns=(
    r'^c\["Modifiers which add a percentage of maximum Energy Shield to your Stun or Ailment Threshold add a percentage of maximum Mana to your Stun or Ailment Threshold instead"\]=',
    r'^c\["Add \d+% of maximum Energy Shield to your (?:Stun|Ailment) Threshold"\]=',
    r'^c\["[^"]*(?:increased|reduced) Impale Magnitude"\]=',
    r'^c\["Bow Attacks have \+\d+% Surpassing chance to fire an additional Projectile"\]='
)
counter=[0]*len(patterns)
def keep(line):
    for i,pattern in enumerate(patterns):
        if re.search(pattern,line,re.I):
            counter[i]+=1
            return False
    return True
f['files'][cache]=''.join(line for line in f['files'][cache].splitlines(keepends=True) if keep(line))
assert counter[0]==1 and counter[1]>0,'launch cache format changed'
print('Reparsed local adapter lines:',counter)

patch=(here/'mobile-compat.patch').read_text(encoding='utf-8')
paths=re.findall(r'^--- a/(.+)$',patch,re.M)
with tempfile.TemporaryDirectory() as d:
 for path in paths:
  p=pathlib.Path(d)/path;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(f['files'][path],encoding='utf-8',newline='\n')
 subprocess.run(['git','apply','--check',str(here/'mobile-compat.patch')],cwd=d,check=True)
 subprocess.run(['git','apply',str(here/'mobile-compat.patch')],cwd=d,check=True)
 for path in paths:f['files'][path]=(pathlib.Path(d)/path).read_text(encoding='utf-8')
with out.open('x',encoding='utf-8') as h:json.dump(f,h,separators=(',',':'))
assert sh(out)==pin['launchBundleSha256'],'different launch bundle; do not stage'
print(f'Validated {len(wanted)} upstream files and {len(paths)} compatibility changes; tested bundle hash matches.')
