# PoB2 Android parity checklist

This is a working checklist, not a certification of complete desktop parity.

| Desktop concept | Android implementation | Verification |
|---|---|---|
| Forge presentation | Native iron/copper theme and skippable fire → FORGE YOUR FUTURE → smoke opening | JVM timing/order/launch-policy checks pass; device animation/touch pending |
| PoB code / XML import | Native bounded zlib/XML decoder | JVM roundtrip and malformed-input checks |
| Public build links | Native HTTPS import for pobb.in, Pastebin, PoB Web and poe.ninja | URL routing checks; live poe.ninja import passes (20 items, 42 gems); other sites need live coverage |
| Smooth import intake | One native sheet, Paste & import, shared-text links, file input, inline retry, queued requests and private draft restoration | Input/request-state JVM checks; actual Share/keyboard/process restore pending |
| Build overview | Native offence/defence cards and PoB display statistics | Engine reference outputs recorded |
| Passive tree | Native Canvas pan/zoom/search/inspect; PoB allocates/refunds | Device check pending |
| Main skill and skill parts | Native selectors mapped to upstream operations | Device check pending |
| Skill/support gems | Native search, replace, enable, visible base level/quality editor with +/- controls, per-gem levels and source explanations, add group with real game/variant IDs | Native edits, metadata/source ownership, level-dependent damage, export/reimport, identity and selection checks pass; phone controls pending |
| Gem sockets and movement | Offline game icons; tap editor; searchable icon replacement picker; drag-to-swap/drop-to-move and equivalent menus; bounded Undo | Whole-node, active-set, generated-source and stale-target JVM checks pass; actual Android gestures/layout pending |
| Equipment | Native equipment board, grouped item panels, compatible search/compare, custom paste, active weapons/utility/jewels/additional slots, bounded icon cache | Real metadata/equip checks; native screens pending |
| Item tiers and rolls | Source-backed single-line modifier tier choices, known item-level gates, quality and existing encoded ranges/variants, reviewed copy and guarded Undo | Real engine preservation/preview/recalc/merge/reimport/Undo/stale checks; grouped/special inference and base/unique replacement deferred |
| Configuration | Native generated controls from PoB configuration schema | Device check pending |
| Calculations | Native detailed stat sections supplied by PoB | Engine panel retrieval passed |
| Notes | Native drafts persist before navigation, set changes and saved-build loading | XML preservation checks; native interactions pending |
| Local builds / export | Private device storage, code copy/share, save copies | Device check pending |
| Multiple build sets | Native selection and duplication for trees, skills, equipment and configuration | Source implemented; device checks pending |
| Unknown XML extensions | Three-way changes against engine snapshots; legacy identities align before normalization | Nested fields, duplicate gems, removals, replacement order and actual engine roundtrip pass |
| Runtime failure recovery | Bounded requests, queue cancellation, native retry and retained saved XML | Source review/compilation; device fault injection pending |
| Older passive-tree layouts | Native renderer currently contains the latest captured 0_5 layout | Other layouts are not implemented in the native renderer; no claim of correct older-layout display |
| Account OAuth login | Not implemented; requires a project-owned OAuth registration | Explicit gap |
| Item-to-trade search | Tap item, native league/base/stat/budget review, official browser search or copy link; known unique names, source-kind matching and explicit ambiguity | 14 query/matching regression groups, 20 real-item query bridge and read-only metadata checks; official login redirect preserves query; signed-in/device checks pending |
| Automatic shopping/build adviser | Listing ingestion, upgrade ranking and broader build-improvement guidance are not implemented | Future scope; current action opens a reviewed official search |
| Timeless-jewel finder / full custom-item crafting UI | Existing imported data retained; specialized editors not implemented | Explicit gap |
| Desktop numerical parity | Original engine is reused; full independent comparison not yet established | Partial reference comparison only |

## Device status

No Android installation or native-screen pass has been recorded yet. Local
emulator attempts exceeded the Windows host's available commit/RAM; the last
attempt prevented even a small JVM from starting, so emulator work was stopped.
The user has offered to try the APK on a phone; results are pending.

## Reference

Random public Forbidden Rites character: POSTEZAOLIXEIRO, level 100 Monk,
Acolyte of Chayula. Source and captured input are in tests/fixtures. Observed
reference Life 1824, ES 4023, Armour 20973 match the public poe.ninja page.

## Source/runtime notes

The runtime currently contains PoB2 0.23.0, from the pinned PoB Web checkout
ee33ce63920f23e634cc30e37d8ad339244dbf34. Raw downloaded assets have SHA256
receipts and enforced lock hashes. The UI is native Android; only the invisible calculation runtime uses
WebView/WASM. No visible web frontend or remote hosted calculation service.
