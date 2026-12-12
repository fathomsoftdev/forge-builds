# Gem icons and moving/swapping

User brief: inspect a Mobalytics guide's small gem icons, add that visual pattern
to the native app and let gems be swapped around. Reference evidence is in the
root DESIGN.md. Keep the Forge blacksmith theme and existing level editor.

Use the pinned PoB Web collection of 902 icon assets and its general name map,
bundled offline with hashes. Present compact, labelled socket groups and an
icon-based searchable replacement picker. A gem tap opens editing/actions.
Long-press drag onto a gem swaps whole gems; dropping on a plus socket moves
the gem to the end of that group. A Move/Swap menu provides the same operations
without dragging. Keep levels, quality, flags and unknown XML fields attached
to the moved gem. Preserve inactive sets and all group/build settings.

Bind operations and pending pickers to the opening build/revision. Source-owned
item/passive groups are read-only for gem movement. Allow the same ordinary gem
combinations as PoB and flag incompatible supports from its actual helper.
Swapping active skills intentionally changes group contents; support order
changes must not silently switch the selected main skill. One-step Undo restores
the preceding XML if no subsequent build mutation has occurred.

Use existing XML reload/calculation/save and the original engine formulas.
No web frontend, network icon dependency or account login. Deliver the next
signed APK through the established Dropbox folder and source backup on USB.
Verify XML preservation, stale targets and real engine transfer/reimport/undo.
Record Android drag/touch/visual acceptance separately.
