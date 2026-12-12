"""Package the current signed APK, source and reproducible audit evidence."""
from datetime import datetime,timezone
import hashlib
import json
from pathlib import Path
import zipfile

ROOT=Path(__file__).resolve().parents[1]
DIST=ROOT/'dist'

def sha(path):
    with path.open('rb') as stream:return hashlib.file_digest(stream,'sha256').hexdigest()

receipt=json.loads((DIST/'apk-receipt.json').read_text())
apk=Path(receipt['apk'])
if sha(apk)!=receipt['sha256']:raise ValueError('APK receipt does not match the signed file')
with zipfile.ZipFile(apk) as archive:
    if archive.testzip():raise ValueError('APK archive CRC check failed')
    for entry in archive.infolist():
        if entry.filename.startswith('assets/'):
            with archive.open(entry) as stream:actual=hashlib.file_digest(stream,'sha256').hexdigest()
            if actual!=sha(ROOT/'app/src/main'/entry.filename):raise ValueError('Packaged asset differs from current source: '+entry.filename)
inputs=[p for p in (ROOT/'app/src/main').rglob('*') if p.is_file()]
if any(p.stat().st_mtime>apk.stat().st_mtime for p in inputs):raise ValueError('Application sources changed after APK build')

version=apk.stem.removeprefix('Forge-Builds-')
source=DIST/f'Forge-Builds-{version}-source.zip'
checksums={}
with zipfile.ZipFile(source,'w',zipfile.ZIP_DEFLATED,compresslevel=6) as archive:
    for path in sorted(ROOT.rglob('*')):
        relative=path.relative_to(ROOT)
        if not path.is_file() or any(part in {'.tools','build','dist','.git','__pycache__'} for part in relative.parts):continue
        if path.suffix in {'.keystore','.partial'} or path.name.startswith(('hs_err_','replay_pid')):continue
        archive.write(path,relative.as_posix());checksums[relative.as_posix()]=sha(path)
    for name in ['engine-verification.json',f'full-engine-{version}.log',f'full-engine-{version}-result.json','trade-verification.json','trade-query-verification.json','trade-items.json','gear-verification.json','gear-state.json','gear-preview.json','gear-before.xml','gear-after.xml','gear-preserved.xml',f'jvm-verification-{version}.log',f'apk-build-{version}.log','native-gem-edit.xml','native-gem-levels.xml','native-gem-damage-high.xml','native-gem-damage-low.xml','native-gem-transfer-before.xml','native-gem-transfer.xml','engine-transfer-export.xml','native-transfer-preserved.xml','engine-reference-export.xml','native-preserved.xml','forge-opening-verification.json','release-verification.json']:
        path=ROOT/'build'/name
        if path.exists():archive.write(path,'verification/'+name)
    reference_image=ROOT/'build/design/poe-ninja-equipment-reference.png'
    if reference_image.exists():archive.write(reference_image,'verification/poe-ninja-equipment-reference.png')
with zipfile.ZipFile(source) as archive:
    if archive.testzip():raise ValueError('Source archive CRC check failed')
manifest={'created_utc':datetime.now(timezone.utc).isoformat(),'apk':receipt,
          'source':{'file':str(source),'bytes':source.stat().st_size,'sha256':sha(source)},
          'engine_summary_sha256':sha(ROOT/'build/engine-verification.json'),
          'upstream_commit':'ee33ce63920f23e634cc30e37d8ad339244dbf34',
          'device_validation':'pending','source_files':checksums}
(DIST/'review-manifest.json').write_text(json.dumps(manifest,indent=2))
print(json.dumps({'apk':str(apk),'apk_sha256':receipt['sha256'],'source':str(source),
                  'source_sha256':manifest['source']['sha256'],'files':len(checksums),'device_validation':'pending'}))
