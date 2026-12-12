"""Reproducible standalone Android build using the project-local toolchain."""
import hashlib,json,os,pathlib,subprocess,zipfile,shutil,sys,tempfile
from importlib.util import spec_from_file_location,module_from_spec
ROOT=pathlib.Path(__file__).resolve().parents[1]
asset_spec=spec_from_file_location('verify_assets',ROOT/'scripts/verify-assets.py');asset_module=module_from_spec(asset_spec);asset_spec.loader.exec_module(asset_module);asset_module.verify()
subprocess.run([sys.executable,str(ROOT/'scripts/prepare-gem-icons.py'),'--check'],check=True,cwd=ROOT)
subprocess.run([sys.executable,str(ROOT/'scripts/prepare-item-art.py'),'--check'],check=True,cwd=ROOT)
subprocess.run([sys.executable,str(ROOT/'scripts/prepare-trade-data.py'),'--check'],check=True,cwd=ROOT)
# With the launch lock, reproduce from both pinned inputs before packaging.
# Do not fall back to mismatched generated assets if either input is missing.
launch_archive=os.environ.get('FORGE_LAUNCH_EXPORT')
if not launch_archive:
  raise FileNotFoundError('Set FORGE_LAUNCH_EXPORT to the pinned 1.0 upstream archive for this checkout.')
with tempfile.TemporaryDirectory() as td:
  original=pathlib.Path(td)/'baseline.json'
  regenerated=pathlib.Path(td)/'launch.json'
  subprocess.run([shutil.which('node') or 'node',str(ROOT/'scripts/bundle-pob-dev.mjs'),'--output='+str(original)],check=True,cwd=ROOT)
  with original.open('rb') as generated, (ROOT/'app/src/main/assets/data/pob-lua-legacy.json').open('rb') as packaged:
    if hashlib.file_digest(generated,'sha256').digest()!=hashlib.file_digest(packaged,'sha256').digest():
      raise ValueError('Packaged legacy rules differ from pinned baseline.')
  subprocess.run([sys.executable,str(ROOT/'scripts/stage-launch-data.py'),str(original),str(pathlib.Path(launch_archive).resolve()),str(regenerated)],check=True,cwd=ROOT)
  with regenerated.open('rb') as generated, (ROOT/'app/src/main/assets/data/pob-lua.json').open('rb') as packaged:
    if hashlib.file_digest(generated,'sha256').digest()!=hashlib.file_digest(packaged,'sha256').digest():
      raise ValueError('Packaged launch data differs from regenerated pinned inputs.')
subprocess.run([shutil.which('node') or 'node',str(ROOT/'scripts/prepare-tree-1_0.mjs'),'--check'],check=True,cwd=ROOT)
subprocess.run([shutil.which('node') or 'node',str(ROOT/'scripts/prepare-tree-art.mjs'),'--check'],check=True,cwd=ROOT)
TC=json.loads((ROOT/'.tools/toolchain.json').read_text())
JAVA=pathlib.Path(TC['java']);BT=pathlib.Path(TC['build_tools']);ANDROID=TC['android_jar']
BUILD=ROOT/'build/apk';DIST=ROOT/'dist';BUILD.mkdir(parents=True,exist_ok=True);DIST.mkdir(exist_ok=True)
def run(args):
  if pathlib.Path(args[0]).name=='java.exe':args=[args[0],'-Xms8m','-Xmx256m','-XX:+UseSerialGC','-XX:ReservedCodeCacheSize=32m','-XX:CompressedClassSpaceSize=32m',*args[1:]]
  elif pathlib.Path(args[0]).name in ('javac.exe','keytool.exe'):args=[args[0],'-J-Xms8m','-J-Xmx128m','-J-XX:+UseSerialGC',*args[1:]]
  print(' '.join(str(a) for a in args[:5]),flush=True)
  subprocess.run([str(a) for a in args],cwd=ROOT,check=True)
classes=BUILD/'classes';dex=BUILD/'dex'
for generated in (classes,dex):
  if generated.is_symlink() or generated.resolve().parent!=BUILD.resolve() or generated.name not in {'classes','dex'}:
    raise ValueError('Refusing to clear an unexpected compilation path: '+str(generated))
  if generated.exists():shutil.rmtree(generated)
  generated.mkdir()
sources=list((ROOT/'app/src/main/java').rglob('*.java'))
run([JAVA/'javac.exe','-encoding','UTF-8','-source','8','-target','8','-classpath',ANDROID,'-d',classes,*sources])
run([JAVA/'java.exe','-cp',BT/'lib/d8.jar','com.android.tools.r8.D8','--lib',ANDROID,'--min-api','26','--output',dex,*classes.rglob('*.class')])
run([BT/'aapt2.exe','compile','--dir',ROOT/'app/src/main/res','-o',BUILD/'resources.zip'])
run([BT/'aapt2.exe','link','-I',ANDROID,'--manifest',ROOT/'app/src/main/AndroidManifest.xml','--min-sdk-version','26','--target-sdk-version','35','--auto-add-overlay','-A',ROOT/'app/src/main/assets','-o',BUILD/'resources.apk',BUILD/'resources.zip'])
unsigned=BUILD/'unsigned.apk'
# aapt2 on Windows can emit backslashes in ZIP member names. Repack once so
# local headers and the central directory use the same portable names.
with zipfile.ZipFile(BUILD/'resources.apk') as resources,zipfile.ZipFile(unsigned,'w') as z:
  for entry in resources.infolist():
    normalized=zipfile.ZipInfo(entry.filename.replace('\\','/'),entry.date_time)
    normalized.compress_type=entry.compress_type
    normalized.external_attr=entry.external_attr
    with resources.open(entry) as reader,z.open(normalized,'w') as writer:
      shutil.copyfileobj(reader,writer,1024*1024)
  for f in dex.glob('*.dex'):z.write(f,f.name)
with zipfile.ZipFile(unsigned) as archive:
  invalid=archive.testzip()
  if invalid:raise ValueError('APK archive integrity failure: '+invalid)
run([BT/'zipalign.exe','-f','4',unsigned,BUILD/'aligned.apk'])
# 1.0 preview: sign in place with the existing development key of the main project.
# The keystore is read where it is; it is never copied into this preview folder.
key=ROOT.parent/'forge-builds-android/.tools/forge-development.keystore'
if not key.exists():raise FileNotFoundError('Existing development keystore not found; refusing to create a different key: '+str(key))
version=__import__('xml.etree.ElementTree',fromlist=['parse']).parse(ROOT/'app/src/main/AndroidManifest.xml').getroot().attrib['{http://schemas.android.com/apk/res/android}versionName']
apk=DIST/f'Forge-Builds-{version}.apk'
run([JAVA/'java.exe','-jar',BT/'lib/apksigner.jar','sign','--ks',key,'--ks-pass','pass:android','--out',apk,BUILD/'aligned.apk'])
run([JAVA/'java.exe','-jar',BT/'lib/apksigner.jar','verify','--verbose',apk])
result={'apk':str(apk),'bytes':apk.stat().st_size,'sha256':hashlib.sha256(apk.read_bytes()).hexdigest()}
(DIST/'apk-receipt.json').write_text(json.dumps(result,indent=2));print(json.dumps(result),flush=True)
