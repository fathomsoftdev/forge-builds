# Item Trade Implementation Plan

> Execute inline with an independent pure-Java query/matching task under
> dispatching-parallel-agents. Use verification-before-completion at handoff.

**Goal:** Tap a build item and open its reviewed search on official PoE2 trade.
**Architecture:** PoB read-only item metadata, source-checked trade catalogue,
native query sheet, pure-Java matching/URL builder, browser handoff.
**Tech Stack:** Android Java Views, existing Lua/WASM engine, Python tooling.
**Spec:** ../specs/2026-11-30-item-trade-design.md

## Constraints and review focus

- Same native app/package/key, API26+, version 0.5.0/code7; planner untouched.
- Exact stat source categories, no invented IDs or ambiguous automatic matches.
- Rare names excluded; actual unique/base identities checked against catalogue.
- Numeric thresholds finite; min/max/order/budget/currency validated; no duplicate
  filters. All URL components safely encoded under a fixed official origin.
- Metadata and controls stay guarded against build/revision changes.
- No build mutation, authenticated backend search, messages or purchases.
- Keyboard/narrow-window controls scroll; errors retain editable choices.

## Tasks

- [x] Inspect pinned PoB trade schema and retrieve current official catalogues.
- [x] Generic metadata builder/check and production catalogue parser.
- [x] Failing/green pure query and stat-matching tests; read-only engine metadata
  tests for rare/unique/special/ambiguous modifiers and preservation.
- [x] Native item action, reviewed league/stat/budget search and browser/copy flow.
- [x] Source review, appropriate tests and real official-page handoff verification.
- [x] Build/sign/check, source package, Dropbox delivery and verified USB copy.

Handoff completed after the source snapshot: APK/source receipts and a 21-file
hash-verified USB release receipt are in dist/. Actual signed-in results and
native phone acceptance remain pending.

## Rulings

- Prior autonomous Work instructions opt out of a new design approval loop.
- Official trade shows a sign-in gate: browser handoff uses the user's existing
  browser session. Authenticated listing results are not claimed without observation.
- Feature-improvement ideas remain future scope; this release implements the
  requested item search before adding a broader build advisor.

- Review fix: both trade actions now scroll with the form in short keyboard-resized windows.
- Index regression: signed short decimals and trailing-decimal values now share the full matcher signature; observed RED then GREEN.
