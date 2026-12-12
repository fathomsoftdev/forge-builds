# Gear layout and tier editing

The user finds the current Gear screen ugly and difficult to manage and wants
the equipment UI to resemble poe.ninja. They also want other item tiers;
gem-to-gem replacement remains available in the gem icon picker.

Use the inspected public Forbidden Rites reference's equipment arrangement:
main/off-hand, helmet/body/gloves/boots, jewellery/belt, flasks/charms and a
separate jewel strip. Keep Forge's iron/copper theme. Tap a slot to open a
readable native item panel with art, rarity-coloured name, grouped modifiers,
stats and clear Swap / Edit tiers controls. Empty slots remain usable.

Swapping uses a searchable compatible-item picker and a before/after comparison.
Item editing creates a planned copy; the original remains in the item list.
Source-backed modifier tier choices use PoB's affix families/order and item level.
Plain imported text does not prove an original affix ID, so display current
rolls rather than inventing a current T number. Ambiguous/unsupported lines must
remain explicit and unchanged until a supported replacement is chosen. Preserve
unrelated modifiers, implicits, augments and item state. Do not run Craft() over
ordinary imported items: that would drop their unmapped modifiers.

Expose existing roll ranges/variants and quality where PoB supplies them.
Compatible alternatives come from PoB's saved item pool. This update focuses on
the clarified modifier-tier request; base/unique database replacement is deferred.
Preview edits
without changing equipped items; apply/equip only the reviewed candidate. Bind
pending operations to build/revision/source state and make Undo safe against
later notes or edits. Use original PoB calculations and private local saving.

Keep native Android, API26+, previous gems/fire features and the signing key.
Deliver APK update, Dropbox phone download and source/audit USB backup. Native
screen/touch acceptance is separate from JVM/engine/artifact checks.

Import steering: one native link/code/XML field, explicit Paste & import and
file/Share intake, retained inline retry, requests queued through startup/busy,
latest-request guards, and private storage for large activity-restoration drafts.
