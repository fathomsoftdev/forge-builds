"""Project-local Android emulator for APK verification; no system SDK changes."""
import concurrent.futures,json,pathlib,xml.etree.ElementTree as ET
from bootstrap import ROOT,TOOLS,get,download,unzip,package
SDK=TOOLS/'sdk';SDK.mkdir(exist_ok=True)
repository=ET.fromstring((TOOLS/'repository.xml').read_bytes())
jobs=[]
for label,package_id in [('emulator','emulator'),('platform-tools','platform-tools')]:
    url,sha=package(repository,package_id);jobs.append((label,url,TOOLS/'downloads'/f'{label}.zip',sha,'sha1'))
images=ET.fromstring(get('https://dl.google.com/android/repository/sys-img/android/sys-img2-1.xml'))
url,sha=package(images,'system-images;android-31;default;x86_64')
url='https://dl.google.com/android/repository/sys-img/android/'+url.rsplit('/',1)[-1]
jobs.append(('system-image',url,TOOLS/'downloads/system-image.zip',sha,'sha1'))
with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
    for f in concurrent.futures.as_completed([pool.submit(download,*j) for j in jobs]):f.result()
for label,*_ in jobs:
    destination=SDK if label!='system-image' else SDK/'system-images/android-31/default'
    if not (TOOLS/(label+'.ready')).exists():unzip(TOOLS/'downloads'/f'{label}.zip',destination);(TOOLS/(label+'.ready')).write_text('ready')
avd=TOOLS/'avd/forge-test.avd';avd.mkdir(parents=True,exist_ok=True)
image=next((SDK/'system-images').rglob('system.img')).parent
config={'AvdId':'forge-test','avd.ini.displayname':'Forge APK verification','abi.type':'x86_64','hw.cpu.arch':'x86_64','hw.cpu.ncore':'2','hw.ramSize':'2048','hw.lcd.width':'1080','hw.lcd.height':'2400','hw.lcd.density':'440','hw.keyboard':'yes','hw.gpu.enabled':'yes','hw.gpu.mode':'swiftshader_indirect','image.sysdir.1':str(image),'disk.dataPartition.size':'2G','tag.id':'default','PlayStore.enabled':'false','showDeviceFrame':'no','hw.camera.back':'none','hw.camera.front':'none','hw.audioInput':'no'}
(avd/'config.ini').write_text('\n'.join(k+'='+v for k,v in config.items()))
(TOOLS/'avd/forge-test.ini').write_text('avd.ini.encoding=UTF-8\npath='+str(avd)+'\ntarget=android-31\n')
print('Emulator ready:',SDK/'emulator/emulator.exe',flush=True)
