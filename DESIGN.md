# Forge gem sockets — reference and implementation

Reference inspected 2026-11-30:
[Mobalytics Flame God Smith guide](https://mobalytics.gg/poe-2/builds/flame-god-smith-kalltrorak),
Skill Gems section. Firecrawl retrieved rendered page text, branding, image URLs
and a full-page screenshot, inspected locally at
`build/design/mobalytics-guide-reference.png`. Only the gem presentation is the
reference; the guide's dated game advice is not used for calculation rules.

Observed: dark panels group each named active skill with its square skill icon
and small round, coloured support-gem artwork. Empty socket circles visually
belong to the same group. The selected build variant determines those groups.
Names and descriptions accompany the icons. Reference branding extraction
reports Roboto, #12121F background, white text and #F2BF43 accents; those are
reference values, not Forge's palette.

Forge retains its existing iron (#0C0A09), copper (#DD9052), bone (#F1E7D6),
serif headings and native controls. Proposed Android adaptation: wrapped rows
of labelled gem sockets; at least 48dp touch targets; square skill frames and
round support frames; a level badge; a plus socket for adding gems. Touch opens
level/quality editing and clear replacement/movement actions. Long-press drag
onto another gem swaps the two whole gems; drop on a group's plus socket moves
the gem to that group. A tap-based Move/Swap menu handles distant groups and
accessibility. One-step Undo is available until the next build mutation.

Gem names remain visible, and icon identity is announced to accessibility.
Source-generated skills explain their equipment/passive ownership and cannot
be dragged into editable gem slots. Incompatible supports remain user-editable
and are labelled using PoB's compatibility check; no new game rules are invented.

Game artwork comes from the pinned PoB Web source's existing icon collection
and name map, plus verified PoE2DB catalogue supplements, bundled offline.
The final bundle has 1,025 images for 1,030 names and art for all 42 reference
gem rows; source hashes, remaining gaps and evidence are in docs/gem-icons.md.
It is not a
copy of Mobalytics branding or guide content. Missing art has an explicit text
fallback. This is an adaptation of the observed pattern, not pixel equivalence
or a claim of Android screenshot acceptance.

## Equipment and import update

Reference inspected 2026-11-30:
[Forbidden Rites reference equipment](https://poe.ninja/poe2/builds/forbiddenrites/character/xandocacm-7109/POSTEZAOLIXEIRO).
The rendered screenshot is `build/design/poe-ninja-equipment-reference.png`.
Observed equipment art is arranged around helmet/body/weapon slots, jewellery,
gloves/belt/boots, with flasks/charms below and jewels separate. Forge adapts that
arrangement to native touch cells; wider item details open on tap. The board
switches to a simple grid in a narrow window, and strips derive their column
count from available width. Additional source-visible equipment gets a separate
strip. Slot labels and item names remain accessible when art is unavailable.

Full-window, resizing item panels and pickers use the iron/copper theme. Tier
edits show real PoB family/order and required item level, then an item preview
with calculated build deltas. Apply saves/equips a copy. Flat imported rolls do
not receive invented original tier labels or unique database ranges. Unsupported
grouped/special lines stay imported; this update does not replace base types.

Import uses one native sheet with an input field, detected source, Paste & import,
file action, inline progress and retained retry text. Incoming links queue through
startup/calculation. No dialog success is claimed from source/compilation alone;
actual Android portrait/landscape, touch and keyboard acceptance remains pending.
