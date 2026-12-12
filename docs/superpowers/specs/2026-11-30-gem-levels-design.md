# Visible gem level editing

The user wants to change gem levels. The app already has a native base-level
and quality editor, but it is hidden in the gem detail menu. Give every gem a
visible **Edit level / quality** button on Skills for ordinary gems. Keep detail,
enable/disable, replace and remove actions.

Show the editable base values separately from PoB's effective values. Obtain
base values and available levels from the same live gem instance and effect
data that PoB uses. The editor has numeric fields and decrement/increment
buttons, followed by Apply/Cancel. Available level bounds are specific to the
gem; a support with only one level stays at that level. Invalid input stays in
the editor with a field error. Apply uses the existing XML reload, calculation
refresh and local save flow. Equipment/passive bonuses remain calculated by PoB.

Generated skills follow their equipment/passive source in PoB. Explain this
ownership instead of offering changes which the engine overwrites. Bind drafts
to their opening build and revision so another import cannot redirect an edit.
Merely being busy keeps the numeric draft open.

The implementation choice is to expose the existing native editor directly,
rather than add persistent inline drafts to every row or introduce a new
calculation path. It is a small, authorized usability refinement. Keep the
blacksmith theme, intro, build format and upstream formulas. Deliver an APK
update through the established Dropbox folder and back up its source on USB.

Verify an actual ordinary gem's base/effective level and quality through the
bundled Lua engine, calculation change, export/reimport and native XML editing.
Android touch/layout acceptance remains a separate phone check.
