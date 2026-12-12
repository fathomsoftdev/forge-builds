# Offline gem artwork

The app bundles **1,025 byte-identical WebP images for 1,030 exact names**,
2,169,420 image bytes. The general builder combines the pinned PoB Web map
(902 names/files) with 128 additional names supported by captured PoE2DB catalogue
records. Shared source URLs reuse the same supplemental image file.

The bundled Forbidden Rites reference has artwork for **42/42 gem rows and
33/33 distinct names**, including Her Declaration and Seraph's Heart. In the
pinned Gems.lua catalogue, **946/961 distinct names** have art. Missing names use
an explicit question-mark marker while their names and editing controls remain.

## Generate and check

Run from the project root:

```powershell
python -B scripts/prepare-gem-icons.py
python -B scripts/prepare-gem-icons.py --check
```

The builder writes `app/src/main/assets/art/gems/index.json` (name to basename)
and the image files beside it. `gem-icons.lock.json` pins input/index/image
hashes, byte counts, source pages and engine identities. The APK build invokes
`--check`, which writes nothing and fails on changed, missing or unexpected
assets, unsafe filenames, duplicate names, malformed WebP containers, changed
engine identities or inconsistent source evidence. Generation refuses unknown
output files instead of deleting them. Review the pin and evidence before any
source upgrade; regenerating a lock is not independent proof of its source.

This pipeline performs no image processing or runtime downloading. It uses
included evidence and source WebPs, so building and verification work offline.
Temporary corruption, missing files, unexpected files and unsafe index paths
were rejected and restored during verification of the original collection.
The final expanded collection also passes the complete membership/hash check.

## Sources

The original collection and its scraper come from
[PoB Web at ee33ce63920f23e634cc30e37d8ad339244dbf34](https://github.com/krauthaufen/pob-web/tree/ee33ce63920f23e634cc30e37d8ad339244dbf34):
`packages/web/src/utils/gem-icon-map.json`, `public/images/gems`, and
`packages/web/scripts/scrape-gem-icons.mjs`. That collection was gathered from
poe2db. The upstream map does not retain original per-image URLs; its actual
included source bytes are hashed rather than reconstructing those URLs.

Supplemental evidence is in `docs/icon-sources/poe2db-gems.json`, with unchanged
WebPs under `docs/icon-sources/gems`. The manifest records engine game/effect
IDs, same-detail-link name/image anchor excerpts, detail page, image URL, capture
context and image hashes. The builder checks these records against the pinned
`src/Data/Gems.lua` member and checks that each source anchor names and links
the same gem/image. Supplemental basenames are derived from the observed URL's
hash, not inferred from a gem name. Sources inspected:

- [PoE2DB Support Gems](https://poe2db.tw/us/Support_Gems)
- [PoE2DB Skill Gems](https://poe2db.tw/us/Skill_Gems)
- [Her Declaration](https://poe2db.tw/us/Her_Declaration): exact game ID and
  variant identify its MothersDeclaration image.
- [Seraph's Heart](https://poe2db.tw/us/Seraphs_Heart): exact game ID and variant
  identify its SeraphsHeart image.

This is general catalogue extraction and verification, with no per-gem scripts,
lookalike art or hand-maintained aliases. No Mobalytics branding/art is bundled.
Path of Exile game artwork belongs to Grinding Gear Games. PoB Web's MIT code
license does not grant separate rights to that artwork; provenance and
attribution are recorded separately from code licences.

## Current content hashes

- Upstream name map: `6b13f289691a6ade6068ba13be2de0f91f12e301b4fc6280918eb7c6d34d599b`
- Packaged index: `2752be8818fdb2c13085392484e1cfe3272e8ca4fd376797458e77c7237effcf`
- Artwork lock: `a1e547c9963d9a3d7be1deafbc25d4f3d00d0ab967a052a8c8ff7f25163ce192`

## Remaining missing catalogue names

- Abyssal Apparition
- Cast on Melee Kill
- Cast on Melee Stun
- Curse on Block
- Detonate Minion
- Gelid Palm
- Grenade
- His Foul Emergence
- His Scattering Calamity
- His Vile Intrusion
- His Winnowing Flame
- Ice Fragments
- Morrigan's Insight
- Smash to Smithereens
- Spectre: {0}

Coverage here is artwork coverage, not a claim of full desktop numerical parity
or observed Android layout/gesture acceptance.
