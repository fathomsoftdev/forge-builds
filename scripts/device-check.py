"""Targeted QA commands for the project emulator, never a physical phone."""
import argparse
import json
import os
from pathlib import Path
import shlex
import subprocess
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[1]
ENV=os.environ.copy()
ENV.update(ANDROID_USER_HOME=str(ROOT/'.tools/android-user'),
           ANDROID_SDK_HOME=str(ROOT/'.tools/test-profile'),
           USERPROFILE=str(ROOT/'.tools/test-profile'))
ADB=ROOT/'.tools/sdk/platform-tools/adb.exe'
SERIAL='emulator-5580'

def adb(*arguments,timeout=20):
    result=subprocess.run([str(ADB),'-s',SERIAL,*arguments],env=ENV,capture_output=True,timeout=timeout)
    if result.returncode:
        raise RuntimeError(result.stderr.decode('utf-8','replace').strip())
    return result.stdout

def shell(*arguments,timeout=20):
    return adb('shell',shlex.join([str(a) for a in arguments]),timeout=timeout).decode('utf-8','replace')

p=argparse.ArgumentParser()
p.add_argument('command',choices=['status','install','launch','capture','ui','tap','text','key','swipe','import'])
p.add_argument('arguments',nargs='*')
a=p.parse_args()
if a.command=='status':
    print(shell('getprop','sys.boot_completed').strip() or 'booting')
elif a.command=='install':
    print(adb('install','-r',json.loads((ROOT/'dist/apk-receipt.json').read_text())['apk'],timeout=180).decode())
elif a.command=='launch':
    print(shell('am','start','-n','com.forge.builds/.MainActivity','--ez','reference','true',timeout=45))
elif a.command=='capture':
    name=a.arguments[0] if a.arguments else 'screen'
    if not name.replace('-','').replace('_','').isalnum():raise ValueError('Invalid screenshot name')
    output=ROOT/'build/screens'/f'{name}.png';output.parent.mkdir(parents=True,exist_ok=True)
    output.write_bytes(adb('exec-out','screencap','-p',timeout=45));print(output)
elif a.command=='ui':
    shell('uiautomator','dump','/sdcard/forge-ui.xml',timeout=45)
    raw=adb('exec-out','cat','/sdcard/forge-ui.xml')
    for node in ET.fromstring(raw).iter('node'):
        if node.get('text') or node.get('content-desc'):
            print(json.dumps({key:node.get(key) for key in ['text','content-desc','class','bounds','clickable']}))
elif a.command=='tap': print(shell('input','tap',*a.arguments))
elif a.command=='text': print(shell('input','text',' '.join(a.arguments).replace(' ','%s')))
elif a.command=='key': print(shell('input','keyevent',*a.arguments))
elif a.command=='swipe': print(shell('input','swipe',*a.arguments))
elif a.command=='import':
    print(shell('am','start','-n','com.forge.builds/.MainActivity','-a','android.intent.action.SEND','-t','text/plain','--es','android.intent.extra.TEXT',a.arguments[0],timeout=45))
