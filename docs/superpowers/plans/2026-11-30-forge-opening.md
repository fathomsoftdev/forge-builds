# Forge Opening Implementation Plan

> Execute inline with superpowers:executing-plans, preserving the existing app.

**Goal:** Deliver the requested fire → Forge your future → smoke opening and a
dark blacksmith visual theme in an updated native APK.

**Architecture:** A native overlay draws bounded flame/ember/smoke effects over
the existing activity while the engine boots. Shared pure Java timing defines
the sequence. UI colours/drawables supply iron and copper throughout the app.

**Tech Stack:** Existing Android Views/Canvas, Java 8-compatible sources, SDK 35,
generated transparent flame art, existing Python/JDK build pipeline.

**Spec:** ../specs/2026-11-30-forge-opening-design.md

## Global Constraints

- Native UI; calculation engine/data and saved build format remain unchanged.
- Exact displayed phrase: FORGE YOUR FUTURE.
- Approximately 4.6 seconds, skippable, no unrequested audio.
- Honour reduced motion; cancel work on detach; import/resume bypasses replay.
- Package artwork locally and keep the same development signing key.

## Review Focus

- A loading/failing engine must not hold the intro open.
- Skip/detach must finish once and leave no ongoing redraw loop.
- Small portrait and landscape screens must keep text readable.
- Android disabled animations must not force an animated sequence.
- A fresh import intent must reach the existing import flow promptly.

## Tasks

- [x] Create/inspect/package a transparent flame asset.
- [x] Add ForgeIntroTimeline and behavioural tests for fire-before-words,
  readable hold, smoke/handoff bounds, reduced motion and launch policy.
- [x] Implement ForgeIntroView with cached glyph fragments and native effects;
  integrate its lifecycle over MainActivity without gating engine startup.
- [x] Retheme Ui, background, system bars, icon and allocated-tree highlights.
- [x] Run applicable JVM checks and focused source review; correct the paint
  opacity reset found during review.
- [x] Compile/sign/version and deliver the updated phone build to the existing
  Dropbox folder: `/Forge Mobile/Forge-Builds-0.2.0.apk`.
- [ ] Device acceptance: portrait/landscape visual frames, actual animation
  smoothness, tap-to-skip and disabled animations. Artwork was inspected;
  local emulator acceptance remains unavailable because of host RAM limits.

## Verification record

- JVM checks pass, including the new fire/text/smoke timing and launch policy.
- APK 0.2.0 / version code 3 compiles; v2/v3 signature verification, ZIP integrity
  and alignment pass. Its signing certificate matches 0.1.1 for updates.
- All five pinned engine assets and the generated flame asset match their hashes.
- Focused read-only review found no material blocker. The rotation paint-opacity
  issue it identified was corrected before the final APK was built.
- `build/forge-opening-verification.json` records artifact checks and explicitly
  leaves Android visual acceptance pending.
