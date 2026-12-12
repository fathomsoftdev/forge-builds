# Item-to-trade search

The user wants features that improve builds beyond desktop PoB and specifically
wants to tap an item in the mobile build and find it on trade. This task adds
that concrete buying workflow to the current native app. It does not change the
separate crafting planner or start a broad optimizer project.

Use a native Find on trade action in the existing item panel. A native scrollable
sheet shows the item's identity, league, matching base/name, selected modifiers
and optional maximum price. Open the reviewed query in the user's browser on the
official PoE2 trade site. Copy search link is an explicit alternative. That site
handles sign-in and transactions. Forge does not collect trade credentials or
send whispers/buy requests.

Source schema comes from the bundled original PoB TradeQuery classes and current
official trade2 data endpoints for leagues, items, stats and filters. Bundle a
hash-pinned snapshot using one generic builder/checker. Reuse PoB's category
helper; validate generated filters against the official catalogue. Full-line
stat-template matches can propose filters; ambiguous local/global candidates
require a choice. Unmatched modifiers remain visible and unselected. No invented
IDs, guessed inverse stats or silent substitution of another modifier type.

Unique names match only when present in the catalogue. Random rare/magic names
are excluded. Known base and rarity are defaults; a supported category allows
broadening beyond the base. Editable numeric thresholds are only prefilled when
the trade stat has a safe single numeric value or the source-backed average of
a flat damage range. More complex modifiers can use presence-only matching.

League selection is visible and remembered. An exact league inferred from the
build source can initialize it; an unknown source needs a league selection.
Budget currency/status/category values come from the official snapshot. Context
guards reject callbacks/actions after a new build or mutation. Preparing a query
does not mutate equipment, item count, main skill, weapon set or saved XML.

Alternatives considered: a hosted listings service would add unnecessary account
and infrastructure requirements; an unfiltered website shortcut would omit the
item details the user asked to carry across. An editable official-site query
keeps the buying flow concrete with the existing Android/PoB architecture.

Version 0.5.0 / code 7, same signing key, API26 minimum. Deliver tested APK,
source/audit archive, Dropbox phone download and USB backup. Logged-in results
and native phone interaction must be distinguished from query/engine checks.
