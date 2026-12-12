"""Capture a reference through the same Java importer used by the Android app."""
import argparse,base64,hashlib,json,subprocess,sys,zlib
from pathlib import Path
parser=argparse.ArgumentParser();parser.add_argument('url');args=parser.parse_args()
root=Path(__file__).resolve().parents[1]
subprocess.run([sys.executable,'-B',str(root/'scripts/verify-jvm.py')],check=True,cwd=root)
java=Path(json.loads((root/'.tools/toolchain.json').read_text())['java'])/'java.exe'
xml=subprocess.check_output([str(java),'-Xmx128m','-cp',str(root/'build/jvm-tests'),
    'com.forge.builds.BuildImportLiveTest',args.url,'--xml'],cwd=root)
code=base64.urlsafe_b64encode(zlib.compress(xml)).decode().rstrip('=')
destination=root/'tests/fixtures';destination.mkdir(exist_ok=True)
(destination/'reference.xml').write_bytes(xml)
(destination/'reference.code').write_text(code)
receipt={'source':args.url,'method':'Production Java HTTPS build importer',
         'xml_sha256':hashlib.sha256(xml).hexdigest(),'xml_bytes':len(xml),'codeLength':len(code)}
(destination/'reference-receipt.json').write_text(json.dumps(receipt,indent=2))
print(json.dumps(receipt))
print('If the character changed, independently verify published statistics before updating the engine test expectations.')
