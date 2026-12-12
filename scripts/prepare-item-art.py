#!/usr/bin/env python3
"""Package byte-identical PoE2 item artwork from captured, verified wiki imageinfo."""

import argparse
import hashlib
import json
from pathlib import Path
import re
import struct
import sys
from urllib.parse import parse_qs, urlencode, urlparse
import urllib.request
import zlib


ROOT = Path(__file__).resolve().parent.parent
SOURCES = ROOT / "docs/item-art-sources"
MANIFEST = SOURCES / "manifest.json"
SOURCE_ICONS = SOURCES / "images"
OUTPUT = ROOT / "app/src/main/assets/art/items"
INDEX = OUTPUT / "index.json"
LOCK = ROOT / "item-art.lock.json"
REFERENCE = ROOT / "build/getItems.json"
ALIAS_MAP = ROOT / "upstream/packages/web/src/utils/item-icon-map.json"
RESOLVER = ROOT / "upstream/packages/web/src/utils/item-images.ts"
COMMIT = "ee33ce63920f23e634cc30e37d8ad339244dbf34"
WIKI_API = "https://www.poe2wiki.net/w/api.php"
MAX_NAMES, MAX_IMAGE_BYTES, MAX_RESPONSE_BYTES = 250, 1024 * 1024, 2 * 1024 * 1024
SAFE_FILENAME = re.compile(r"wiki_[0-9a-f]{24}\.(png|webp)", re.ASCII)
SAFE_RESPONSE = re.compile(r"[A-Za-z0-9_-]+\.json", re.ASCII)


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
        raise ValueError(f"Missing or non-regular file: {path}")
    return path.read_bytes()


def read_json(path):
    return json.loads(read_file(path), object_pairs_hook=reject_duplicate_keys)


def file_record(path):
    data = read_file(path)
    return {"path": path.relative_to(ROOT).as_posix(), "bytes": len(data), "sha256": sha256(data)}


def validate_name(name):
    if (not isinstance(name, str) or not name.strip() or name != name.strip()
            or len(name) > 256 or any(ord(c) < 32 or c == "|" for c in name)):
        raise ValueError(f"Invalid item lookup name: {name!r}")


def validate_filename(filename):
    if not isinstance(filename, str) or not SAFE_FILENAME.fullmatch(filename):
        raise ValueError(f"Unsafe item artwork basename: {filename!r}")


def validate_url(url, image=False):
    parsed = urlparse(url)
    if (parsed.scheme != "https" or parsed.netloc != "www.poe2wiki.net"
            or parsed.username or parsed.password or parsed.fragment
            or (image and not parsed.path.startswith("/images/"))):
        raise ValueError(f"Unexpected wiki source URL: {url!r}")


def filename_for(url):
    validate_url(url, image=True)
    extension = Path(urlparse(url).path).suffix.lower()
    if extension not in (".png", ".webp"):
        raise ValueError(f"Source image is not PNG/WebP: {url}")
    return "wiki_" + sha256(url.encode("utf-8"))[:24] + extension


def validate_image(data, filename):
    """Validate native PNG/WebP structure without editing or transcoding bytes."""
    validate_filename(filename)
    if not data or len(data) > MAX_IMAGE_BYTES:
        raise ValueError(f"Empty or oversized image: {filename}")
    if filename.endswith(".png"):
        if data[:8] != b"\x89PNG\r\n\x1a\n":
            raise ValueError(f"Invalid PNG signature: {filename}")
        offset, dimensions, ended, has_data = 8, None, False, False
        while offset + 12 <= len(data):
            size = struct.unpack_from(">I", data, offset)[0]
            kind = data[offset + 4:offset + 8]
            start, end = offset + 8, offset + 8 + size
            if end + 4 > len(data) or zlib.crc32(data[offset + 4:end]) & 0xffffffff != struct.unpack_from(">I", data, end)[0]:
                raise ValueError(f"Invalid PNG chunk/CRC: {filename}")
            if offset == 8:
                if kind != b"IHDR" or size != 13:
                    raise ValueError(f"Missing PNG IHDR: {filename}")
                width, height, depth, colour, compression, filtering, interlace = struct.unpack_from(">IIBBBBB", data, start)
                depths = {0: (1, 2, 4, 8, 16), 2: (8, 16), 3: (1, 2, 4, 8), 4: (8, 16), 6: (8, 16)}
                if (not (1 <= width <= 4096 and 1 <= height <= 4096)
                        or depth not in depths.get(colour, ()) or compression or filtering or interlace not in (0, 1)):
                    raise ValueError(f"Invalid PNG dimensions/encoding: {filename}")
                dimensions = {"format": "PNG", "width": width, "height": height}
            elif kind == b"IHDR":
                raise ValueError(f"Duplicate PNG IHDR: {filename}")
            if kind == b"IDAT":
                has_data = has_data or size > 0
            if kind == b"IEND":
                if size != 0:
                    raise ValueError(f"Invalid PNG IEND: {filename}")
                ended = True
            offset = end + 4
            if ended:
                break
        if not ended or not has_data or not dimensions or offset != len(data):
            raise ValueError(f"Truncated PNG or trailing bytes: {filename}")
        return dimensions
    if (len(data) < 20 or data[:4] != b"RIFF" or data[8:12] != b"WEBP"
            or struct.unpack_from("<I", data, 4)[0] + 8 != len(data)):
        raise ValueError(f"Invalid WebP container: {filename}")
    offset, dimensions = 12, None
    while offset + 8 <= len(data):
        kind, size = data[offset:offset + 4], struct.unpack_from("<I", data, offset + 4)[0]
        start, end = offset + 8, offset + 8 + size
        if end > len(data):
            raise ValueError(f"Truncated WebP chunk: {filename}")
        if kind == b"VP8 ":
            if size < 10 or data[start + 3:start + 6] != b"\x9d\x01\x2a":
                raise ValueError(f"Invalid VP8 image: {filename}")
            width, height = struct.unpack_from("<HH", data, start + 6)
            dimensions = {"format": "WebP", "width": width & 0x3fff, "height": height & 0x3fff}
        elif kind == b"VP8L":
            if size < 5 or data[start] != 0x2f:
                raise ValueError(f"Invalid VP8L image: {filename}")
            bits = struct.unpack_from("<I", data, start + 1)[0]
            dimensions = {"format": "WebP", "width": (bits & 0x3fff) + 1, "height": ((bits >> 14) & 0x3fff) + 1}
        offset = end + (size & 1)
    if offset != len(data) or not dimensions or not all(1 <= dimensions[k] <= 4096 for k in ("width", "height")):
        raise ValueError(f"Missing WebP payload or invalid dimensions: {filename}")
    return dimensions


def file_title(name, aliases):
    validate_name(name)
    return "File:" + aliases.get(name, name + " inventory icon") + ".png"


def wiki_query(titles):
    return WIKI_API + "?" + urlencode({"action": "query", "titles": "|".join(titles), "prop": "imageinfo",
                                      "iiprop": "url", "format": "json", "origin": "*"})


def lookup_names(items):
    if isinstance(items, dict):
        items = items["items"]
    if not isinstance(items, list):
        raise ValueError("Items export must be an array or an object containing items")
    names = []
    for item in items:
        name = item.get("name") if item.get("rarity", "").upper() == "UNIQUE" else item.get("baseName")
        if name:
            validate_name(name)
            names.append(name)
    return names


def response_pages(data):
    pages = data.get("query", {}).get("pages", {})
    if not isinstance(pages, dict):
        raise ValueError("Wiki imageinfo response has no page dictionary")
    result = {}
    for page in pages.values():
        if "missing" in page or not page.get("imageinfo"):
            continue
        if page.get("ns") != 6 or not page.get("title", "").startswith("File:"):
            raise ValueError("Wiki imageinfo response contains a non-file identity")
        info = page["imageinfo"][0]
        validate_url(info["url"], image=True)
        validate_url(info["descriptionurl"])
        if page["title"] in result:
            raise ValueError(f"Repeated wiki file title: {page['title']}")
        result[page["title"]] = {"pageId": page["pageid"], "imageUrl": info["url"], "descriptionUrl": info["descriptionurl"]}
    return result


def check_directory(directory, expected, label, allow_missing=False):
    if not directory.exists() and allow_missing:
        return
    if directory.is_symlink() or not directory.is_dir():
        raise ValueError(f"Missing or non-directory {label}: {directory}")
    actual = set()
    for entry in directory.iterdir():
        if entry.is_symlink() or not entry.is_file():
            raise ValueError(f"Non-regular entry in {label}: {entry.name}")
        if entry.name != "index.json":
            validate_filename(entry.name)
        actual.add(entry.name)
    if actual - expected or (expected - actual and not allow_missing):
        raise ValueError(f"{label} membership differs; missing={sorted(expected - actual)}, extra={sorted(actual - expected)}")


def source_snapshot():
    manifest = read_json(MANIFEST)
    if manifest.get("schemaVersion") != 1 or manifest.get("upstreamCommit") != COMMIT:
        raise ValueError("Invalid item artwork source manifest")
    aliases = read_json(ALIAS_MAP)
    expected_inputs = {"aliases": file_record(ALIAS_MAP), "resolver": file_record(RESOLVER)}
    if manifest["upstreamInputs"] != expected_inputs:
        raise ValueError("Pinned upstream item aliases/resolver differ from source manifest")
    responses, evidence = {}, []
    for capture in manifest["captures"]:
        filename = capture["response"]["path"]
        if not SAFE_RESPONSE.fullmatch(filename):
            raise ValueError(f"Unsafe source response basename: {filename!r}")
        path = SOURCES / filename
        record = file_record(path)
        if capture["response"] != {"path": filename, "bytes": record["bytes"], "sha256": record["sha256"]}:
            raise ValueError(f"Captured response hash/size differs: {filename}")
        parsed = urlparse(capture["requestUrl"])
        params = parse_qs(parsed.query)
        if (parsed.scheme + "://" + parsed.netloc + parsed.path != WIKI_API
                or any(params.get(key) != [value] for key, value in {"action": "query", "prop": "imageinfo", "iiprop": "url", "format": "json", "origin": "*"}.items())):
            raise ValueError("Unexpected captured MediaWiki imageinfo query")
        titles = params.get("titles", [""])[0].split("|")
        if not 1 <= len(titles) <= 50 or sorted(titles) != sorted(capture["requestedTitles"]):
            raise ValueError("Captured imageinfo query differs from requested file identities")
        pages = response_pages(read_json(path))
        if pages.keys() - set(titles):
            raise ValueError("Source response contains an unrequested file title")
        if filename in responses:
            raise ValueError("Repeated source response")
        responses[filename] = pages
        evidence.append(capture)
    mapping, icons, entries, missing = {}, {}, [], []
    for entry in manifest["entries"]:
        name, title = entry["name"], entry["fileTitle"]
        validate_name(name)
        if title != file_title(name, aliases) or name in mapping or name in missing:
            raise ValueError(f"Duplicate name or unsupported item-to-file identity: {name}")
        pages = responses[entry["response"]]
        if title not in pages:
            if entry.get("status") != "missing" or set(entry) != {"name", "fileTitle", "response", "status"}:
                raise ValueError(f"Unresolved item has misleading source art: {name}")
            missing.append(name)
            continue
        source = pages[title]
        if any(entry.get(key) != value for key, value in source.items()):
            raise ValueError(f"Item artwork evidence differs from imageinfo: {name}")
        filename = entry["filename"]
        if filename != filename_for(source["imageUrl"]):
            raise ValueError(f"URL-derived artwork basename differs: {name}")
        validate_url(entry["finalUrl"], image=True)
        data = read_file(SOURCE_ICONS / filename)
        dimensions = validate_image(data, filename)
        if (len(data) != entry["bytes"] or sha256(data) != entry["sha256"] or dimensions != entry["image"]):
            raise ValueError(f"Source item artwork hash/size/header differs: {filename}")
        if filename in icons and icons[filename] != data:
            raise ValueError(f"Conflicting source artwork basename: {filename}")
        mapping[name], icons[filename] = filename, data
        entries.append(entry)
    if not mapping:
        raise ValueError("Source manifest has no verified item artwork")
    if len({name.casefold() for name in icons}) != len(icons):
        raise ValueError("Case-colliding artwork filenames")
    check_directory(SOURCE_ICONS, set(icons), "source item images")
    index_bytes = json_bytes(mapping)
    lock = {
        "schemaVersion": 1,
        "source": {"project": "PoB Web item resolver + PoE2Wiki MediaWiki imageinfo", "upstreamCommit": COMMIT,
                   "repository": "https://github.com/krauthaufen/pob-web", "upstreamInputs": expected_inputs,
                   "api": WIKI_API, "artworkOwner": "Grinding Gear Games",
                   "rightsNote": "PoB Web's MIT code license does not grant rights to Grinding Gear Games artwork."},
        "sourceManifest": file_record(MANIFEST), "captures": evidence, "entries": entries,
        "missingNames": sorted(missing), "nameCount": len(mapping), "iconCount": len(icons),
        "totalIconBytes": sum(map(len, icons.values())),
        "index": {"path": INDEX.relative_to(ROOT).as_posix(), "bytes": len(index_bytes), "sha256": sha256(index_bytes)},
        "icons": {name: {"bytes": len(data), "sha256": sha256(data)} for name, data in sorted(icons.items())},
    }
    return mapping, icons, index_bytes, lock


def check_bundle(mapping, icons, index_bytes, lock):
    if read_json(INDEX) != mapping or read_file(INDEX) != index_bytes:
        raise ValueError("Packaged item index differs from verified source names")
    if read_json(LOCK) != lock or read_file(LOCK) != json_bytes(lock):
        raise ValueError("Item artwork lock differs from source provenance or content hashes")
    check_directory(OUTPUT, set(icons) | {"index.json"}, "packaged item artwork")
    for filename, source_bytes in icons.items():
        data = read_file(OUTPUT / filename)
        validate_image(data, filename)
        if data != source_bytes:
            raise ValueError(f"Packaged item artwork differs from unchanged source bytes: {filename}")


def download(url, limit):
    validate_url(url)
    request = urllib.request.Request(url, headers={"User-Agent": "ForgeBuilds-art-provenance/1.0", "Accept-Encoding": "identity"})
    with urllib.request.urlopen(request, timeout=25) as response:
        validate_url(response.geturl())
        data = response.read(limit + 1)
        if len(data) > limit:
            raise ValueError(f"Source response exceeds {limit} byte bound")
        return data, response.geturl(), response.headers.get("Content-Type", "")


def collect(args):
    """An explicit bounded refresh; never used by normal generation/check."""
    aliases = read_json(ALIAS_MAP)
    names = sorted(set(lookup_names(read_json(Path(args.collect_from_items)))))
    if not 1 <= len(names) <= MAX_NAMES:
        raise ValueError(f"Collection requires 1..{MAX_NAMES} distinct exact lookup names")
    if MANIFEST.exists():
        raise ValueError("A source manifest already exists; use a fresh reviewed source directory for an upgrade")
    titles = sorted(set(file_title(name, aliases) for name in names))
    captures, responses = [], {}
    imported = read_json(Path(args.import_capture)) if args.import_capture else None
    for offset in range(0, len(titles), 50):
        batch = titles[offset:offset + 50]
        url = wiki_query(batch)
        if imported:
            if len(titles) > 50:
                raise ValueError("Imported capture supports one batch of at most 50 titles")
            url = imported["requestUrl"]
            response_name = imported["responsePath"]
            response_bytes = read_file(SOURCES / response_name)
            if sorted(parse_qs(urlparse(url).query).get("titles", [""])[0].split("|")) != batch:
                raise ValueError("Imported capture requested different lookup file titles")
        else:
            response_bytes, final_url, content_type = download(url, MAX_RESPONSE_BYTES)
            response_name = "wiki_" + sha256(url.encode("utf-8"))[:24] + ".json"
            SOURCES.mkdir(parents=True, exist_ok=True)
            (SOURCES / response_name).write_bytes(response_bytes)
        pages = response_pages(json.loads(response_bytes, object_pairs_hook=reject_duplicate_keys))
        captures.append({"requestUrl": url, "requestedTitles": batch,
                         "response": {"path": response_name, "bytes": len(response_bytes), "sha256": sha256(response_bytes)}})
        responses.update({title: (response_name, pages.get(title)) for title in batch})
    # Include only redirects explicitly present in the pinned upstream alias map.
    names = sorted(set(names) | {name for name in aliases if file_title(name, aliases) in responses and responses[file_title(name, aliases)][1]})
    entries, downloaded = [], {}
    SOURCE_ICONS.mkdir(parents=True, exist_ok=True)
    for name in names:
        title = file_title(name, aliases)
        response_name, page = responses[title]
        entry = {"name": name, "fileTitle": title, "response": response_name}
        if page is None:
            entry["status"] = "missing"
        else:
            url = page["imageUrl"]
            filename = filename_for(url)
            if filename not in downloaded:
                path = SOURCE_ICONS / filename
                if path.exists():
                    # Existing bytes are a cache only after successful image validation.
                    data, final_url, content_type = read_file(path), url, "image/" + path.suffix[1:]
                else:
                    data, final_url, content_type = download(url, MAX_IMAGE_BYTES)
                dimensions = validate_image(data, filename)
                path.write_bytes(data)
                downloaded[filename] = {"filename": filename, "bytes": len(data), "sha256": sha256(data),
                                        "image": dimensions, "finalUrl": final_url, "contentType": content_type}
            entry.update(page)
            entry.update(downloaded[filename])
        entries.append(entry)
    manifest = {"schemaVersion": 1, "upstreamCommit": COMMIT,
                "upstreamInputs": {"aliases": file_record(ALIAS_MAP), "resolver": file_record(RESOLVER)},
                "input": file_record(Path(args.collect_from_items).resolve()),
                "lookupRule": "UNIQUE uses exact name; other rarities use exact baseName; additional names use only pinned upstream redirects.",
                "captures": captures, "entries": entries}
    MANIFEST.write_bytes(json_bytes(manifest))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="check source evidence, index, membership and hashes offline; write nothing")
    parser.add_argument("--collect-from-items", metavar="JSON", help="explicit bounded source collection from an exported items array (network required)")
    parser.add_argument("--import-capture", metavar="JSON", help="reuse one saved API response/capture metadata during collection")
    args = parser.parse_args()
    try:
        if args.check and (args.collect_from_items or args.import_capture):
            raise ValueError("--check cannot collect or import source data")
        if args.import_capture and not args.collect_from_items:
            raise ValueError("--import-capture requires --collect-from-items")
        if args.collect_from_items:
            collect(args)
        mapping, icons, index_bytes, lock = source_snapshot()
        if not args.check:
            check_directory(OUTPUT, set(icons) | {"index.json"}, "packaged item artwork", allow_missing=True)
            for path in (INDEX, LOCK):
                if path.is_symlink() or (path.exists() and not path.is_file()):
                    raise ValueError(f"Refusing to replace non-regular file: {path}")
            OUTPUT.mkdir(parents=True, exist_ok=True)
            for filename, data in icons.items():
                (OUTPUT / filename).write_bytes(data)
            INDEX.write_bytes(index_bytes)
            LOCK.write_bytes(json_bytes(lock))
        check_bundle(mapping, icons, index_bytes, lock)
        print(f"{'Checked' if args.check else 'Generated and checked'} {len(icons)} unchanged PNG/WebP icons "
              f"({lock['totalIconBytes']:,} bytes), {len(mapping)} exact item lookup names.")
        print(f"Packaged index SHA256: {lock['index']['sha256']}")
        print(f"Lock SHA256: {sha256(read_file(LOCK))}")
        print("Source names without art: " + json.dumps(lock["missingNames"], ensure_ascii=False))
        if REFERENCE.exists():
            names = lookup_names(read_json(REFERENCE))
            missing = sorted(set(names) - mapping.keys())
            print(f"Reference coverage: {sum(name in mapping for name in names)}/{len(names)} rows; "
                  f"{len(set(names)) - len(missing)}/{len(set(names))} distinct exact lookup names.")
            print("Reference names without art: " + json.dumps(missing, ensure_ascii=False))
        return 0
    except (OSError, ValueError, KeyError, TypeError) as error:
        print(f"Item artwork {'check' if args.check else 'generation'} failed: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
