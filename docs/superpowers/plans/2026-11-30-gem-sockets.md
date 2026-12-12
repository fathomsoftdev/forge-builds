# Gem Sockets Implementation Plan

> Execute inline with focused parallel work on the independent asset and XML
> domains under superpowers:dispatching-parallel-agents; review before delivery.

**Goal:** Offline gem artwork, compact native gem groups and replace/move/swap.
**Architecture:** Hash-checked icon builder; native cached icon/socket/picker
views; context-bound pure Java XML transfers; existing editXml engine/save path.
**Tech Stack:** Existing Android Java/Views/drag-and-drop, Python, Lua/WASM.
**Spec:** ../specs/2026-11-30-gem-sockets-design.md and root DESIGN.md.

## Global constraints and review focus

- Preserve blacksmith intro/theme, native UI, API26 minimum and signing key.
- Version 0.3.0 / code 5. No formula changes or remote icon loading.
- Preserve whole Gem nodes, inactive sets, group/build flags and metadata.
- Reject source-generated groups and stale build/revision targets.
- Support order must not change selected main skill; active swaps intentionally
  change group contents. Incompatibility is visible, not a guessed restriction.
- Drag and tap paths share the same transfer command; accessible names/fallback.
- Cancelled drops/pickers never mutate; Undo never overwrites later edits.
- Phone visual/gesture acceptance is pending unless observed on a device.

## Independent interfaces

Asset builder: `scripts/prepare-gem-icons.py` (generate or `--check`), writes
`app/src/main/assets/art/gems/index.json` (name -> basename), WebP files beside
it, and root `gem-icons.lock.json` (provenance/hashes). Do not alter icon pixels.

Transfer core: `new GemTransfer(String buildId,int revision,int group,int gem)`;
`checkContext(String buildId,int revision)`; `swap(String buildId,int revision,
String xml,int destinationGroup,int destinationGem)`; `move(String buildId,
int revision,String xml,int destinationGroup)`. Swaps complete Gem nodes;
move appends to the destination. Both reject invalid/generated/stale targets.

## Tasks

- [x] Build/check general icon packaging and document provenance/coverage.
- [x] Write failing transfer regressions; implement and prove XML/context safety.
- [x] Add native icon cache, wrapping sockets, drag/drop and searchable icon picker.
- [x] Wire level/actions, replacement, transfer menus and bounded Undo.
- [x] Extend live metadata for compatibility using the existing PoB helper.
- [x] Run JVM, real engine transfer/save/undo checks and focused source review.
- [x] Build/sign/verify, package, upload and make a verified USB release copy.

## Verification and review record

- Transfer core: 12 regressions observed RED against no-op scaffolding, then
  GREEN for real whole-node transfers and context/schema guards.
- Socket compatibility assertion was observed failing before the PoB-derived
  metadata extension; full real-engine suite now passes without frame warnings.
- Actual native swap → PoB export → Java canonical merge → PoB reimport retains
  gem identity/level/quality, duplicate-support extension metadata and main group.
  Restoring the pre-transfer snapshot restores original reference results.
- Review identified Undo overwriting subsequently saved notes. A negative
  notes-after-move regression failed first, then passed with the full-XML guard.
- Review's keyboard sizing issue is addressed with a full-window, weighted
  results list. Support picker kind is passed explicitly to fix its subtitle.
  Source review/compilation is distinct from unobserved phone keyboard behavior.
- API35/Java8 native compilation passed. Gesture/layout/device acceptance remains
  pending, including distant group movement, cancelled drops, keyboard and Undo.
- Active-skill reordering follows PoB's existing ordinal semantics; group/build
  fields remain unchanged. Support-only reordering retains active selection.
- Artwork verification: pinned 902-file collection plus 128 additional exact
  names from general PoE2DB catalogue evidence. Final bundle: 1,025 unchanged
  WebPs, 1,030 names, 2,169,420 image bytes. All 42 reference rows/33 names have
  art. Pinned Gems.lua coverage is 946/961 distinct names; 15 remaining gaps are
  explicitly listed in docs/gem-icons.md and use the labelled fallback.
- Icon index and every file pass membership, source-evidence and hash checks.
  Her Declaration and Seraph's Heart were filled through the same general
  supplemental source-entry verification, with exact game IDs/detail evidence.
- Delivery: signed 0.3.0 / code 5 APK uploaded to
  `/Forge Mobile/Forge-Builds-0.3.0.apk`. Update certificate matches 0.2.1.
  Source/audit archive and eleven release files were hash-verified on
  `<local release folder>`. The source ZIP snapshots this plan
  before final transfer; external release receipts record completed delivery.
