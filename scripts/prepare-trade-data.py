"""Build/check the generic PoE2 trade catalogue from captured official data."""
import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import re
import sys
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
SOURCES = ROOT / 'docs/trade-sources'
OUTPUT = ROOT / 'app/src/main/assets/data/trade'
LOCK = ROOT / 'trade-data.lock.json'
KINDS = ('leagues', 'items', 'stats', 'filters')
LIMIT = 2 * 1024 * 1024


def digest(data):
    return hashlib.sha256(data).hexdigest()


def unique_keys(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError('Duplicate JSON key: ' + key)
        result[key] = value
    return result


def load(data):
    return json.loads(data, object_pairs_hook=unique_keys)


def read(path):
    if path.is_symlink() or not path.is_file():
        raise ValueError('Expected a regular catalogue file: ' + str(path))
    if path.stat().st_size > LIMIT:
        raise ValueError('Catalogue exceeds the size limit: ' + str(path))
    return path.read_bytes()


def text(value):
    if not isinstance(value, str) or not value or len(value) > 4096 or any(ord(c) < 32 and c not in '\n\t' for c in value):
        raise ValueError('Invalid trade catalogue text')


def validate(kind, value):
    rows = value.get('result')
    if not isinstance(rows, list) or not rows:
        raise ValueError('Missing official catalogue results: ' + kind)
    count = 0
    if kind == 'leagues':
        seen = set()
        for row in rows:
            text(row['id'])
            if row.get('realm') != 'poe2' or row['id'] in seen:
                raise ValueError('Unexpected/duplicate league identity')
            seen.add(row['id'])
        return len(rows)
    groups = set()
    stat_ids = set()
    for group in rows:
        text(group['id'])
        if group['id'] in groups:
            raise ValueError('Duplicate catalogue group')
        groups.add(group['id'])
        for row in group.get('filters' if kind == 'filters' else 'entries', []):
            count += 1
            if kind == 'items':
                text(row['type'])
                if row.get('name'):
                    text(row['name'])
            else:
                text(row['id'])
                if kind == 'stats':
                    text(row['text'])
                    # Official metadata contains multiple text aliases for an ID.
                    if not row['id'].startswith(group['id'] + '.'):
                        raise ValueError('Wrong stat source category')
                    stat_ids.add(row['id'])
                for option in row.get('option', {}).get('options', []):
                    if option.get('id') is not None:
                        text(option['id'])
                    text(option['text'])
    if count < 1 or count > 50000:
        raise ValueError('Unexpected catalogue record count')
    return count


def refresh():
    captures = {}
    SOURCES.mkdir(parents=True, exist_ok=True)
    for kind in KINDS:
        url = 'https://www.pathofexile.com/api/trade2/data/' + kind
        request = urllib.request.Request(url, headers={'User-Agent': 'ForgeBuilds/0.5 trade-catalogue', 'Accept': 'application/json'})
        with urllib.request.urlopen(request, timeout=20) as response:
            if response.geturl() != url:
                raise ValueError('Unexpected catalogue redirect')
            data = response.read(LIMIT + 1)
            if len(data) > LIMIT:
                raise ValueError('Catalogue exceeds its byte bound')
            validate(kind, load(data))
            (SOURCES / (kind + '.json')).write_bytes(data)
            captures[kind] = {'url': url, 'status': response.status, 'contentType': response.headers.get('Content-Type'),
                              'capturedUtc': datetime.now(timezone.utc).isoformat(), 'transport': 'HTTPS GET', 'source': 'Grinding Gear Games trade2'}
    (SOURCES / 'captures.json').write_text(json.dumps(captures, indent=2) + '\n', encoding='utf-8')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    parser.add_argument('--refresh', action='store_true', help='explicit bounded refresh from the four official endpoints')
    args = parser.parse_args()
    if args.check and args.refresh:
        raise ValueError('--check does not make network requests')
    if args.refresh:
        refresh()
    captures = load(read(SOURCES / 'captures.json'))
    records = {}
    counts = {}
    payloads = {}
    for kind in KINDS:
        data = read(SOURCES / (kind + '.json'))
        counts[kind] = validate(kind, load(data))
        capture = captures[kind]
        if capture['url'] != 'https://www.pathofexile.com/api/trade2/data/' + kind or capture['status'] != 200:
            raise ValueError('Catalogue provenance is not a successful official request')
        payloads[kind + '.json'] = data
        records[kind] = {'bytes': len(data), 'sha256': digest(data), 'records': counts[kind], 'capture': capture}
    lock = {'schemaVersion': 1, 'source': 'Grinding Gear Games official PoE2 trade2 metadata',
            'captureSha256': digest(read(SOURCES / 'captures.json')), 'catalogues': records,
            'rightsNote': 'Game metadata belongs to Grinding Gear Games. No item listings or account tokens are bundled.'}
    lock_bytes = (json.dumps(lock, indent=2, sort_keys=True) + '\n').encode('utf-8')
    if not args.check:
        OUTPUT.mkdir(parents=True, exist_ok=True)
        for name, data in payloads.items():
            target = OUTPUT / name
            if target.is_symlink() or target.exists() and not target.is_file():
                raise ValueError('Unexpected catalogue output: ' + str(target))
            target.write_bytes(data)
        if LOCK.is_symlink():
            raise ValueError('Unexpected catalogue lock target')
        LOCK.write_bytes(lock_bytes)
    if not OUTPUT.is_dir() or OUTPUT.is_symlink() or set(p.name for p in OUTPUT.iterdir()) != set(payloads):
        raise ValueError('Packaged catalogue membership differs')
    for name, data in payloads.items():
        if read(OUTPUT / name) != data:
            raise ValueError('Packaged catalogue differs from source: ' + name)
    if read(LOCK) != lock_bytes:
        raise ValueError('Catalogue lock differs from its source captures')
    print(('Checked' if args.check else 'Generated and checked') + ' official PoE2 trade data: ' + json.dumps(counts))
    print('Trade data lock SHA256: ' + digest(lock_bytes))


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, KeyError, TypeError) as error:
        print('Trade metadata check failed: ' + str(error), file=sys.stderr)
        sys.exit(1)
