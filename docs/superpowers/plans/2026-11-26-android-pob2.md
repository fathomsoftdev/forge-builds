# Android PoB2 Implementation Plan

> Execute inline using executing-plans. Keep all work in this new project.

**Goal:** Deliver a signed Android APK with native controls and real on-device
PoB2 calculations, including import of PoB share links.

**Architecture:** Native Android Java UI communicates with a local-only hidden
engine runtime. Reuse the pinned PoB Web worker and bundled Lua/WASM assets.
Persist complete PoB XML and reuse PoB's serialization and computations.

**Tech Stack:** Android SDK 35, Java 17, Android Views/Canvas, PoB Lua/WASM,
Node 24 build tooling and Python packaging scripts.

**Spec:** ../../design.md

## Global Constraints
- No Forge planner edits or installed-app changes.
- Actual APK and native visible UI; no hosted site dependency.
- Preserve upstream math and license notices.
- Import codes and public PoB links; preserve complete build XML.
- Offline calculations, edits, save and export.

## Review Focus
- Invalid compressed inputs and decompression limits.
- Untrusted XML external entities and URL schemes.
- Failed imports retain the current valid build.
- Asynchronous responses cannot replace a newer build with old data.
- Unknown XML fields survive editing and export.

## Tasks
- [x] Bootstrap portable toolchain and pin upstream/assets with hashes.
- [x] Prove upstream engine boot, real-build import and finite calculations.
- [x] Test and implement safe PoB code/XML/link handling and build persistence.
- [x] Implement native engine bridge, overview and import/export.
- [x] Implement native tree, skills, gear, configuration, calculations and notes.
- [x] Exercise real import/edit/recalculate/export and build/sign the APK.
- [x] Review source, fix material findings with regressions and record parity gaps.
- [ ] Complete Android installation, native UI and lifecycle acceptance on a phone.

## Progress
User selected APK/native Android and requested maximum practical parity, plus
PoB links. Proceeding from that explicit build instruction without another
design approval round. No worktree is needed: this is an independent new app.

November 30: JVM/live-import and real Lua/WASM integration checks pass, including
native XML editing/preservation interoperability. Signed APK produced. Local
emulator exhausted host memory; no native-device pass is claimed. User offered
to try the APK on a phone. See docs/AUDIT.md and docs/parity.md for remaining work.
