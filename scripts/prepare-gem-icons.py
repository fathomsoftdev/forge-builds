#!/usr/bin/env python3
"""Package the pinned, local PoB Web gem artwork without changing its bytes."""

import argparse
import hashlib
from html.parser import HTMLParser
import json
from pathlib import Path
import re
import struct
import sys
from urllib.parse import urljoin, urlparse


ROOT = Path(__file__).resolve().parent.parent
SOURCE_MAP = ROOT / "upstream/packages/web/src/utils/gem-icon-map.json"
SOURCE_ICONS = ROOT / "upstream/packages/web/public/images/gems"
OUTPUT = ROOT / "app/src/main/assets/art/gems"
INDEX = OUTPUT / "index.json"
LOCK = ROOT / "gem-icons.lock.json"
REFERENCE = ROOT / "build/getGems.json"
SUPPLEMENTAL = ROOT / "docs/icon-sources/poe2db-gems.json"
SUPPLEMENTAL_ICONS = SUPPLEMENTAL.parent / "gems"
COMMIT = "ee33ce63920f23e634cc30e37d8ad339244dbf34"
SAFE_FILENAME = re.compile(r"[A-Za-z0-9_][A-Za-z0-9_-]*\.webp", re.ASCII)
RESERVED_STEMS = {"con", "prn", "aux", "nul"} | {
    prefix + str(number) for prefix in ("com", "lpt") for number in range(1, 10)
}


def json_bytes(value):
    return (json.dumps(value, ensure_ascii=False, sort_keys=True, indent=2) + "\n").encode("utf-8")


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def reject_duplicate_keys(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Duplicate JSON key: {key!r}")
        result[key] = value
    return result


def read_file(path):
    if path.is_symlink() or not path.is_file():
        raise ValueError(f"Missing or non-regular file: {path.relative_to(ROOT)}")
    return path.read_bytes()


def read_json(path):
    return json.loads(read_file(path), object_pairs_hook=reject_duplicate_keys)


def validate_filename(filename):
    if (not isinstance(filename, str) or not SAFE_FILENAME.fullmatch(filename)
            or filename[:-5].lower() in RESERVED_STEMS):
        raise ValueError(f"Unsafe gem icon filename: {filename!r}")


def validate_map(mapping, label):
    if not isinstance(mapping, dict) or not mapping:
        raise ValueError(f"{label} must be a nonempty name-to-basename object")
    for name, filename in mapping.items():
        if not isinstance(name, str) or not name.strip():
            raise ValueError(f"Invalid gem name in {label}: {name!r}")
        validate_filename(filename)


def validate_webp(data, label):
    """Check the RIFF body, chunk bounds and a real VP8/VP8L image header."""
    if (len(data) < 20 or data[:4] != b"RIFF" or data[8:12] != b"WEBP"
            or struct.unpack_from("<I", data, 4)[0] + 8 != len(data)):
        raise ValueError(f"Invalid WebP container: {label}")
    offset, image_found = 12, False
    while offset + 8 <= len(data):
        kind = data[offset:offset + 4]
        size = struct.unpack_from("<I", data, offset + 4)[0]
        start, end = offset + 8, offset + 8 + size
        if end > len(data):
            raise ValueError(f"Truncated WebP chunk: {label}")
        if kind == b"VP8 ":
            if size < 10 or data[start + 3:start + 6] != b"\x9d\x01\x2a":
                raise ValueError(f"Invalid VP8 image header: {label}")
            width, height = struct.unpack_from("<HH", data, start + 6)
            if not (width & 0x3fff) or not (height & 0x3fff):
                raise ValueError(f"Empty VP8 image: {label}")
            image_found = True
        elif kind == b"VP8L":
            if size < 5 or data[start] != 0x2f:
                raise ValueError(f"Invalid VP8L image header: {label}")
            image_found = True
        offset = end + (size & 1)
    if offset != len(data) or not image_found:
        raise ValueError(f"Missing image payload or invalid WebP padding: {label}")


class EvidenceAnchor(HTMLParser):
    """Read normalized source excerpts as data; never execute their markup."""

    def __init__(self, fragment, page):
        super().__init__(convert_charrefs=True)
        self.page, self.href, self.images, self.text = page, None, [], []
        self.feed(fragment)

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "a":
            self.href = urljoin(self.page, attrs.get("href", ""))
        elif tag == "img" and attrs.get("src"):
            self.images.append(urljoin(self.page, attrs["src"]))

    def handle_data(self, data):
        self.text.append(data)


def supplemental_snapshot(base_mapping):
    manifest_bytes = read_file(SUPPLEMENTAL)
    manifest = json.loads(manifest_bytes, object_pairs_hook=reject_duplicate_keys)
    if manifest.get("schemaVersion") != 1 or not isinstance(manifest.get("entries"), list):
        raise ValueError("Invalid supplemental source manifest")
    catalogue = manifest["engineCatalogue"]
    # 1.0 launch: pob-lua.json is the 1.0 bundle; icon evidence stays pinned to the legacy (0.5) Gems.lua.
    if catalogue["path"] != "app/src/main/assets/data/pob-lua-legacy.json" or catalogue["member"] != "src/Data/Gems.lua":
        raise ValueError("Unexpected supplemental engine catalogue path")
    engine_bytes = read_file(ROOT / catalogue["path"])
    if sha256(engine_bytes) != catalogue["sha256"]:
        raise ValueError("Supplemental engine catalogue hash differs")
    gems = json.loads(engine_bytes)["files"][catalogue["member"]]
    if sha256(gems.encode("utf-8")) != catalogue["memberSha256"]:
        raise ValueError("Supplemental Gems.lua member hash differs")
    identities = {}
    for entry in re.finditer(r'^\t\["([^"\n]+)"\] = \{\n(.*?)(?=^\t\},?\s*$)', gems, re.M | re.S):
        fields = dict(re.findall(r'^\t\t(name|gameId|variantId|grantedEffectId) = "((?:\\.|[^"\\])*)",', entry.group(2), re.M))
        name = fields.pop("name", None)
        if name:
            identities.setdefault(name, []).append({"metadataId": entry.group(1), **fields})
    mapping, icons, entries = {}, {}, []
    for entry in manifest["entries"]:
        name, filename, image_url = entry["name"], entry["filename"], entry["imageUrl"]
        validate_map({name: filename}, "supplemental map")
        if name in base_mapping or name in mapping:
            raise ValueError(f"Duplicate/overridden supplemental gem name: {name!r}")
        if entry["engine"] not in identities.get(name, []):
            raise ValueError(f"Supplemental gem identity differs from pinned engine: {name}")
        if (urlparse(image_url).netloc != "cdn.poe2db.tw" or not image_url.startswith("https://")
                or not image_url.endswith(".webp")):
            raise ValueError(f"Unexpected supplemental image URL: {image_url}")
        if filename != "poe2db_" + sha256(image_url.encode("utf-8"))[:20] + ".webp":
            raise ValueError(f"Supplemental URL-derived basename differs: {filename}")
        evidence = entry["evidence"]
        image_anchor = EvidenceAnchor(evidence["imageAnchor"], entry["sourcePage"])
        name_anchor = EvidenceAnchor(evidence["nameAnchor"], entry["sourcePage"])
        if (image_anchor.href != entry["detailPage"] or name_anchor.href != entry["detailPage"]
                or image_url not in image_anchor.images or "".join(name_anchor.text).strip() != name):
            raise ValueError(f"Supplemental name/image evidence differs: {name}")
        detail = evidence.get("detailIdentity")
        if detail and (detail["gameId"] != entry["engine"]["gameId"] or detail["page"] != entry["detailPage"]):
            raise ValueError(f"Supplemental detailed identity differs: {name}")
        data = read_file(SUPPLEMENTAL_ICONS / filename)
        validate_webp(data, filename)
        if len(data) != entry["bytes"] or sha256(data) != entry["sha256"]:
            raise ValueError(f"Supplemental source icon hash/size mismatch: {filename}")
        if filename in icons and icons[filename] != data:
            raise ValueError(f"Conflicting supplemental basename: {filename}")
        mapping[name], icons[filename] = filename, data
        entries.append({key: entry[key] for key in (
            "name", "filename", "engine", "sourcePage", "detailPage", "imageUrl", "bytes", "sha256"
        )})
    check_directory(SUPPLEMENTAL_ICONS, set(icons), "supplemental source icons")
    return mapping, icons, {
        "manifest": {"path": SUPPLEMENTAL.relative_to(ROOT).as_posix(), "bytes": len(manifest_bytes), "sha256": sha256(manifest_bytes)},
        "capturedAt": manifest["capturedAt"], "engineCatalogue": catalogue,
        "pages": manifest["pages"], "entries": entries,
    }


def check_directory(directory, expected, label, allow_missing=False):
    if not directory.exists() and allow_missing:
        return
    if directory.is_symlink() or not directory.is_dir():
        raise ValueError(f"Missing or non-directory {label}: {directory.relative_to(ROOT)}")
    actual = set()
    for entry in directory.iterdir():
        if entry.is_symlink() or not entry.is_file():
            raise ValueError(f"Non-regular entry in {label}: {entry.name!r}")
        if entry.name != "index.json":
            validate_filename(entry.name)
        actual.add(entry.name)
    extra = actual - expected
    missing = expected - actual
    if extra or (missing and not allow_missing):
        raise ValueError(f"{label} membership differs; missing={sorted(missing)}, extra={sorted(extra)}")


def source_snapshot():
    source_map_bytes = read_file(SOURCE_MAP)
    mapping = json.loads(source_map_bytes, object_pairs_hook=reject_duplicate_keys)
    validate_map(mapping, "source map")
    filenames = set(mapping.values())
    # Android assets and Windows checkouts must agree on case-sensitive basenames.
    if len({name.casefold() for name in filenames}) != len(filenames):
        raise ValueError("Case-colliding gem icon filenames")
    check_directory(SOURCE_ICONS, filenames, "source icons")
    icons = {name: read_file(SOURCE_ICONS / name) for name in sorted(filenames)}
    for filename, data in icons.items():
        validate_webp(data, filename)
    upstream_name_count = len(mapping)
    extra_mapping, extra_icons, supplemental = supplemental_snapshot(mapping)
    if set(icons) & extra_icons.keys():
        raise ValueError("Supplemental filenames overlap upstream filenames")
    mapping.update(extra_mapping)
    icons.update(extra_icons)
    if len({name.casefold() for name in icons}) != len(icons):
        raise ValueError("Case-colliding packaged gem icon filenames")
    index_bytes = json_bytes(mapping)
    lock = {
        "schemaVersion": 2,
        "source": {
            "project": "PoB Web",
            "repository": "https://github.com/krauthaufen/pob-web",
            "commit": COMMIT,
            "mapPath": SOURCE_MAP.relative_to(ROOT).as_posix(),
            "iconsPath": SOURCE_ICONS.relative_to(ROOT).as_posix(),
            "collectionEvidence": "upstream/packages/web/scripts/scrape-gem-icons.mjs",
            "originalSite": "https://poe2db.tw/",
            "artworkOwner": "Grinding Gear Games",
            "rightsNote": "PoB Web's MIT code license does not grant rights to Grinding Gear Games artwork.",
        },
        "sourceMap": {"bytes": len(source_map_bytes), "sha256": sha256(source_map_bytes)},
        "supplementalSource": supplemental,
        "index": {
            "path": INDEX.relative_to(ROOT).as_posix(),
            "bytes": len(index_bytes),
            "sha256": sha256(index_bytes),
        },
        "nameCount": len(mapping),
        "upstreamNameCount": upstream_name_count,
        "supplementalNameCount": len(extra_mapping),
        "iconCount": len(icons),
        "totalIconBytes": sum(len(data) for data in icons.values()),
        "icons": {name: {"bytes": len(data), "sha256": sha256(data)} for name, data in icons.items()},
    }
    return mapping, icons, index_bytes, lock


def check_bundle(mapping, icons, index_bytes, expected_lock):
    index = read_json(INDEX)
    validate_map(index, "packaged index")
    if index != mapping or read_file(INDEX) != index_bytes:
        raise ValueError("Packaged index differs from the canonical source map")
    lock = read_json(LOCK)
    if not isinstance(lock, dict) or not isinstance(lock.get("icons"), dict):
        raise ValueError("Invalid gem icon lock file")
    for filename in lock["icons"]:
        validate_filename(filename)
    if lock != expected_lock or read_file(LOCK) != json_bytes(expected_lock):
        raise ValueError("Gem icon lock differs from source provenance, index, or icon hashes")
    check_directory(OUTPUT, set(icons) | {"index.json"}, "packaged icons")
    for filename, source_bytes in icons.items():
        data = read_file(OUTPUT / filename)
        validate_webp(data, filename)
        if len(data) != len(source_bytes) or sha256(data) != lock["icons"][filename]["sha256"]:
            raise ValueError(f"Packaged icon hash/size mismatch: {filename}")
        if data != source_bytes:
            raise ValueError(f"Packaged icon differs from source bytes: {filename}")


def report_reference(mapping):
    if not REFERENCE.exists():
        print("Reference coverage: build/getGems.json absent (not required for packaging).")
        return
    groups = read_json(REFERENCE)
    if not isinstance(groups, list):
        raise ValueError("Reference build/getGems.json must contain a group array")
    names = [gem["name"] for group in groups for gem in group.get("gems", []) if gem.get("name")]
    unique = set(names)
    missing = sorted(unique - mapping.keys())
    print(f"Reference coverage: {sum(name in mapping for name in names)}/{len(names)} gem rows; "
          f"{len(unique) - len(missing)}/{len(unique)} distinct names (exact matches).")
    print("Reference names without art: " + json.dumps(missing, ensure_ascii=False))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="verify existing index, membership and all hashes; write nothing")
    args = parser.parse_args()
    try:
        mapping, icons, index_bytes, lock = source_snapshot()
        if not args.check:
            # Refuse unknown/stale files rather than deleting anything from the asset tree.
            check_directory(OUTPUT, set(icons) | {"index.json"}, "packaged icons", allow_missing=True)
            for path in (INDEX, LOCK):
                if path.is_symlink() or (path.exists() and not path.is_file()):
                    raise ValueError(f"Refusing to replace non-regular file: {path.relative_to(ROOT)}")
            OUTPUT.mkdir(parents=True, exist_ok=True)
            for filename, data in icons.items():
                (OUTPUT / filename).write_bytes(data)
            INDEX.write_bytes(index_bytes)
            LOCK.write_bytes(json_bytes(lock))
        check_bundle(mapping, icons, index_bytes, lock)
        print(f"{'Checked' if args.check else 'Generated and checked'} {len(icons)} byte-identical WebP icons "
              f"({lock['totalIconBytes']:,} bytes), {len(mapping)} exact names.")
        print(f"Source map SHA256: {lock['sourceMap']['sha256']}")
        print(f"Packaged index SHA256: {lock['index']['sha256']}")
        print(f"Lock SHA256: {sha256(read_file(LOCK))}")
        report_reference(mapping)
        return 0
    except (OSError, ValueError, KeyError, TypeError) as error:
        print(f"Gem icons {'check' if args.check else 'generation'} failed: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
