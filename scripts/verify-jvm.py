"""Run Android-independent import and XML preservation checks with the local JDK."""
import json
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
JAVA = Path(json.loads((ROOT / '.tools/toolchain.json').read_text())['java'])
OUTPUT = ROOT / 'build/jvm-tests'
OUTPUT.mkdir(parents=True, exist_ok=True)
sources = ROOT / 'app/src/main/java/com/forge/builds'
tests = ['BuildCodecTest', 'BuildDocumentTest', 'BuildXmlMergeTest', 'BuildLinksTest', 'ForgeIntroTimelineTest', 'GemEditTest', 'GemTransferTest', 'GemUndoTest', 'BuildImportInputTest', 'ImportRequestStateTest','ItemArtSourceTest','TradeSearchTest','TreeVersionMergeTest','LevelPlanTest']
if '--live' in sys.argv:
    tests.append('BuildImportLiveTest')
subprocess.run([str(JAVA / 'javac.exe'), '-J-Xmx128m', '-encoding', 'UTF-8', '-d', str(OUTPUT),
                *[str(sources / (name + '.java')) for name in ['BuildCodec', 'BuildDocument', 'BuildXmlMerge', 'BuildLinks', 'BuildImporter', 'ForgeIntroTimeline', 'GemEdit', 'GemTransfer', 'GemUndo', 'ImportRequestState','ItemArtSource','TradeSearch','LevelPlan']],
                *[str(ROOT / 'tests' / (name + '.java')) for name in tests + ['BuildEngineRoundtripTest','GearEngineRoundtripTest','TradeCatalogFixtureTest']]], check=True, cwd=ROOT)
for name in tests:
    arguments = []
    if name == 'BuildImportLiveTest':
        arguments.append(json.loads((ROOT / 'tests/fixtures/reference-receipt.json').read_text())['source'])
    subprocess.run([str(JAVA / 'java.exe'), '-Xmx256m', '-cp', str(OUTPUT), 'com.forge.builds.' + name, *arguments], check=True, cwd=ROOT)
