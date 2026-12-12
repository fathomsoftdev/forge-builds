# Forge Builds for Android

## Screenshots

<img src="docs/screenshots/build.jpg" alt="Build overview" width="180"> <img src="docs/screenshots/tree.jpg" alt="Passive tree with level slider" width="180"> <img src="docs/screenshots/skills.jpg" alt="Skills and supports" width="180"> <img src="docs/screenshots/gear.jpg" alt="Gear" width="180"> <img src="docs/screenshots/tools.jpg" alt="Build tools" width="180">


> **0.7.0.** App id `com.forge.builds`. 1.0 game data from PoB2 `dev` commit
> d6633d6 (`launchExport` in `pob-dev.lock.json`); older builds keep the legacy rules
> (`pob-lua-legacy.json`). MIT licensed; see `LICENSE` and `THIRD-PARTY-NOTICES.md`.

> **0.7.0-preview4.** Level slider on the tree screen (view only): the build's own tree sets are the
> checkpoints (level from the set title, else a notes line naming the set); point budget by PoB2's
> Build.lua rules (`engine/preview-1_0.lua` forgeLevelPlan, `LevelPlan.java`; tests
> `tests/level-plan.mjs`, `tests/LevelPlanTest.java`, fixture `scripts/make-level-plan-fixture.mjs`).
> Tree names no longer overlap. Keystone honesty lines (`KeystoneNotes.java`) and a deletable
> "known 1.0 changes" gem table (`KnownChanges.java`).
>
> **0.7.0-preview3 (1.0 tree preview).** Look-and-feel pass over preview2: passive tree
> art from GGG's official export (`grindinggear/poe2-skilltree-export` @ 73854d1, vendored
> unmodified in `upstream/ggg-skilltree-1_0/`, pinned by `files.lock.json`; index by
> `node scripts/prepare-tree-art.mjs`), incl. per-class/ascendancy icon overrides; blue-black
> iron theme with ivory text; a small hammer strike beside "Warming the forge" while the
> engine loads. Tree geometry, layout and engine are unchanged from preview2. The export repo
> has no license file; see the report before redistributing the art.
>
> **0.7.0-preview2 (1.0 tree preview).** Separate app id `com.forge.builds.preview`,
> installs beside 0.6.1. "1.0 preview: stats may be wrong until PoB2 releases 1.0."
> Engine: PoB2 `dev` commit 31aa878 (merged 1.0 tree, PR #2699 + #2707), plus the
> pinned diffs of open PoB2 PRs #2683 #2698 #2701 #2703 #2704 #2705 #2706, plus a few
> Forge parsing rules tagged `FORGE (our code)`. Pins: `pob-dev.lock.json`,
> `upstream/pob-dev-files.json` (git blob hash per file), `upstream/pob-prs/`.
> Build: `node scripts/bundle-pob-dev.mjs` (also rewrites PoB2's LuaJIT-only syntax,
> `+=`, `continue`, `?.`, `|a| ->`, to Lua 5.2 for the WASM runtime), then
> `node scripts/prepare-tree-1_0.mjs`, `node scripts/prepare-engine.mjs`; test:
> `node tests/tree-1_0.mjs`. Gem, item and unique data are PoB2 0.24 (0.5 game data).

Native Android PoB2 build planning for players using a phone. The APK bundles
the original PoB Lua calculations through the PoB Web WASM bridge. All visible
screens use Android Views or Canvas. Calculations, local saves and export work
without a hosted service; importing a public link uses HTTPS.

## Test build

Version **0.5.0** is a development build, signed with the project development
key. The APK and SHA-256 receipt are in `dist/`. Android 8/API 26 is the declared
minimum. Android device/UI validation is still pending; this is not a complete
desktop-parity release.

Tap an equipped item in **Gear → Find on trade**. Choose the league, review the
base and checked modifiers, optionally set a price limit, then **Open trade
search**. Forge opens the official PoE2 trade site in your browser; sign in there
if requested. The complete filters survive the official login redirect. Copy
search link is also available. This flow never changes your build or contacts a
seller. Random rare names are excluded; known unique names are searchable.

Trade filters use captured official metadata: 6 PoE2 leagues, 3,901 item entries
and 8,317 stat entries (including aliases). Ambiguous local/global matches need
a choice; unmapped modifiers stay visible and unchecked. Numeric fields are
minimums, with a midpoint for supported flat-damage ranges. Full account-signed
listing results and native phone interaction remain unobserved. Data provenance
and refresh/check commands are in `docs/item-trade.md`.

**Gear** now opens a compact native equipment arrangement inspired by poe.ninja.
Tap a slot for item art, grouped modifiers and Swap / Edit tiers & rolls. Tier
choices use PoB's modifier series and known item level. Review the calculated
change, then **Equip planned copy**; the original stays in the library. Undo
restores the preceding build until another edit occurs. Existing encoded ranges
and variants, plus supported item quality, are editable through the same preview.
Unknown imported current tiers are not guessed. Grouped/hybrid and special
modifier inference, base replacement and unique database replacement are deferred.

**Import** accepts a link, code or XML in one screen. **Paste & import** reads the
clipboard only when tapped. Android Share can send a build directly to Forge.
Links embedded in shared text are recognized; multiple build links need a choice.
Incoming requests wait through engine startup/calculation, errors retain corrected
input for retry, and large drafts use private cache files across activity restore.

Item art includes all 20 reference equipment rows offline. Other source identities
resolve through the same exact-name wiki API/redirect map as upstream PoB Web,
with bounded private caching and a readable fallback when unavailable. See
`docs/item-art.md`. This does not require a hosted calculation service.

This version adds the blacksmith theme: charcoal iron, copper controls and an
anvil/flame icon. A native opening ignites fire, reveals **FORGE YOUR FUTURE**,
then dissolves the lettering into smoke. Tap anywhere to enter. Android's
disabled-animation setting skips it, as do incoming build links and activity
restoration. Engine startup runs underneath the opening. Artwork provenance
and the animation acceptance boundary are in `docs/forge-art.md`.

On **Skills**, tap a named gem icon to edit its base level/quality or choose
**Replace gem** or **Move / swap**. The replacement picker includes icons and
search. Hold and drag onto another gem to swap the two, or onto a group's **+**
socket to move the gem there. **Undo last gem move / swap** restores the preceding
build until another edit occurs. Whole gems carry their level, quality and
other saved fields. Equipment/passive-granted skills explain their source.

Artwork is bundled offline; provenance, hash checks and missing-art coverage are
in `docs/gem-icons.md`. A question mark explicitly marks unavailable artwork.
Names and accessible controls remain usable. Level badges show PoB totals;
the editor separates base values from totals with equipment/passive bonuses.
Available levels and support-compatibility hints come from PoB's own data.

Install the APK on an Android phone, open Forge Builds, wait for the local
engine to start, and select **Open example**. The bundled Forbidden Rites Monk
has reference Life **1824**, Energy Shield **4023**, and Armour **20973**.
Paste a PoB code or supported public link through **Import**. **More** exposes
configuration, detailed calculations, notes, build sets and saved builds.

## Architecture and provenance

- `app/src/main/java/com/forge/builds`: native screens, passive Canvas, private
  build storage, bounded code/XML decoding, explicit HTTPS link handlers.
- `EngineBridge`: serial native-to-worker protocol with startup/request deadlines
  and explicit restart after runtime failure. Its invisible WebView serves only
  bundled assets from a private synthetic origin.
- `BuildXmlMerge`: canonical XML plus normalized engine snapshots. Apply engine
  changes while retaining unknown nested fields; use mutation indices to
  distinguish duplicate gems during replacement/removal.
- `scripts/prepare-engine.mjs`: deterministic adapters around the pinned upstream
  worker, including read-only skill queries and real gem indices.
- `engine/extensions.lua`: input readiness checks and item-slot validation using
  the actual PoB APIs. Calculation formulas remain in the bundled upstream code.
- `engine/gear.lua`: source-backed metadata, isolated catalogue/probe clones,
  nonmutating previews and guarded planned-copy commits. Assigned crafting IDs
  follow supported tier edits; unknown neighboring lines are preserved.

PoB Web source is pinned to
[`ee33ce63920f23e634cc30e37d8ad339244dbf34`](https://github.com/krauthaufen/pob-web/tree/ee33ce63920f23e634cc30e37d8ad339244dbf34).
The captured runtime reports PoB2 **0.23.0**. It is not a claim of equivalence to
every later desktop version. `engine-assets.lock.json` pins the downloaded
runtime/data/license bytes; bootstrap and APK build verify those hashes.
Full upstream notices are included under `app/src/main/assets/licenses` and
available from the app's About dialog.

## Build and verify

Current build tooling targets Windows x64. Use Python 3.11+, Node 24, git, and
JDK 17 plus Android build-tools 35 (`scripts/bootstrap.py` downloads them and
writes `.tools/toolchain.json` with their locations).

The source ZIP does not include `upstream/` (except the pin files
`upstream/pob-dev-files.json` and `upstream/pob-prs/*.diff`) or generated engine
assets. Before building, restore `upstream/` from the pins in this repository:
- PoB Web at commit `ee33ce63920f23e634cc30e37d8ad339244dbf34` (root of `upstream/`).
- PoB2 `dev` at the commit in `pob-dev.lock.json` into
  `upstream/vendor/PathOfBuilding-PoE2` (checked file by file against
  `upstream/pob-dev-files.json`), plus the pull-request diffs listed in
  `pob-dev.lock.json` under `upstream/pob-prs/` (each pinned by SHA-256).
- GGG's `poe2-skilltree-export` at `73854d1` in `upstream/ggg-skilltree-1_0/`.

Game art is not included in this repository (it belongs to Grinding Gear
Games). The `prepare-*` scripts do not download it; they copy it from local
sources and verify every file against the hashes in the lock files:
- Tree art (`prepare-tree-art.mjs`): from GGG's `poe2-skilltree-export` checkout
  at `73854d1` in `upstream/ggg-skilltree-1_0/`, checked against that folder's
  `files.lock.json` (not included here; it lists each file's path and SHA-256).
- Gem icons (`prepare-gem-icons.py`): 1,025 icons. Most come from the PoB Web
  checkout (`upstream/packages/web/public/images/gems`). 123 extra icons must be
  downloaded by hand into `docs/icon-sources/gems/` from the `imageUrl` of each
  entry in `docs/icon-sources/poe2db-gems.json`; the script checks each SHA-256.
- Item art (`prepare-item-art.py`): 19 images must be placed by hand in
  `docs/item-art-sources/images/`, using the wiki URLs and hashes in
  `docs/item-art-sources/manifest.json` and `item-art.lock.json`.
  (`--collect-from-items` re-collects from the PoE2 wiki, but it needs an
  exported items list and writes a new capture; it is not a pinned re-fetch.)

Then download the 1.0 export archive named by `launchExport.archiveUrl` in
`pob-dev.lock.json` and check it against `launchExport.archiveSha256`.

Run from this directory (PowerShell):

```powershell
$env:FORGE_LAUNCH_EXPORT = '<path to the verified 1.0 archive .tar.gz>'
$env:GIT_CONFIG_PARAMETERS = "'core.autocrlf=false'"   # git must be on PATH
node scripts/bundle-pob-dev.mjs --output=app/src/main/assets/data/pob-lua-legacy.json
python -B scripts/stage-launch-data.py app/src/main/assets/data/pob-lua-legacy.json $env:FORGE_LAUNCH_EXPORT build/pob-lua-launch.json
Move-Item build/pob-lua-launch.json app/src/main/assets/data/pob-lua.json
node scripts/prepare-engine.mjs
python -B scripts/verify-assets.py
python -B scripts/verify-jvm.py
node tests/engine.mjs
node tests/ruleset-switch.mjs
python -B scripts/build-apk.py
```

`core.autocrlf` must be off: otherwise git rewrites line endings and the pinned
bundle hashes no longer match. `stage-launch-data.py` refuses any output whose
hash differs from `launchBundleSha256`.

The APK builder verifies archive integrity, aligns it, signs it with a
development key, verifies the signature, and writes `dist/apk-receipt.json`.
The aligned unsigned APK stays at `build/apk/aligned.apk` for release signing
with your own key. No keys are included in this repository.

## Limits and audit

See `docs/parity.md` for implemented features and missing desktop tools, and
`docs/AUDIT.md` for review findings, fixes, evidence and outstanding device work.
Live end-to-end URL verification currently covers the selected poe.ninja build;
the other public-link routes have routing checks rather than complete live
coverage. Account OAuth, automated trade-listing comparisons, specialized jewel
tools and base/unique database replacement are not implemented.
