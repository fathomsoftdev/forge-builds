# Visible Gem Level Editing Implementation Plan

> Execute inline with superpowers:executing-plans. The user supplied the feature
> and established autonomous native app development and phone delivery.

**Goal:** Make gem base-level and quality editing visible and usable on Skills.

**Architecture:** Extend the existing getGems adapter with live base values and
available levels. Reuse the native XML edit/reload/save flow, expose its editor
directly, and retain current gem details/actions.

**Tech Stack:** Existing Java Android Views, pinned Lua/WASM engine, Node/JVM checks.

**Spec:** ../specs/2026-11-30-gem-levels-design.md

## Global Constraints

- Actual Android APK; preserve blacksmith theme and launch animation.
- Use per-gem levels from PoB data; do not change calculation formulas.
- Distinguish base from effective values, preserve unrelated XML and skill sets.
- Apply recalculates and saves; invalid input leaves the dialog open.
- Keep the signing key; version 0.2.1 / code 4; existing Dropbox/USB delivery.

## Review Focus

- Equipment/skill scaling makes effective values differ from editable base values.
- Fixed-level supports and missing level data must not suggest arbitrary levels.
- Keyboard input must commit correctly and remain available after validation errors.
- Editing while the engine is busy must not silently discard a dialog's changes.
- Cancel/background must not apply unsaved numeric drafts.

## Task 1 — Expose and verify gem editing

- [x] Add a failing real-engine assertion for base values/available levels and
  a normal gem level edit; run `node tests/engine.mjs` and inspect the failure.
- [x] Extend `scripts/prepare-engine.mjs` gem response with baseLevel/baseQuality
  and availableLevels from the actual gem/effect. Regenerate worker assets.
- [x] Expose a visible edit button in `MainActivity.skills`; label base versus
  total values. Keep details/actions separate and reachable.
- [x] Improve `editGem` with typed numeric fields and +/- controls; validate
  levels against availableLevels, keep invalid input open, use existing editXml.
- [x] Run JVM/engine checks, including changed calculations and export/reimport.
- [x] Obtain focused read-only review and address material findings.
- [x] Build/sign/check update certificate, package source/audit, upload APK and
  save a verified USB release copy. Record device acceptance as pending.

## Execution evidence

- The new real-engine base-level assertion failed with undefined versus 18
  before extending the gem adapter. Metadata assertions now pass.
- JVM checks pass, including actual reference XML editing/preservation and the
  draft-context guard. Its imported-build case was observed failing before the
  guard and passes for imported, revised and copied builds after the guard.
- Focused review identified the stale-target issue and source-generated skills
  whose edits PoB overwrites. Both were corrected. The source-ownership assertion
  failed before metadata support and now passes for ordinary, item and passive
  skills. Generated groups suppress actions that their rebuild would discard.
- The full original Lua/WASM suite passes without frame warnings. Purity of Ice
  base level 18 → 10 and quality 0 → 12 survive export/reimport. In the isolated
  Fireball fixture, level 20 versus 10 produces DPS 124.92202899364 versus
  32.774861685343, and the changed result survives export/reimport.
- Verification note: the reference's conditional Barkskin armour was unchanged
  under its current conditions. The direct damage test therefore uses a normal
  Fireball fixture from the bundled Gems.lua entry. No formula was altered.
- Phone keyboard/touch/layout acceptance remains pending; no emulator pass is
  claimed on this resource-limited host.
- Delivery completed: `/Forge Mobile/Forge-Builds-0.2.1.apk` in Dropbox and eight
  hash-verified files in `<local release folder>`. The source ZIP
  snapshots this plan before final transfer; external receipts record delivery.
  APK signing certificate matches 0.2.0 and version code is 4.
