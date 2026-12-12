# Forge Builds for Android

Build an actual Android APK for console players using only a phone. The visible
interface uses native Android controls, with the PoB2 calculation engine bundled
on device. There is no hosted website or remote desktop dependency.

The engine is the existing PoB2 Lua source, running through the established
PoB Web WebAssembly bridge. A hidden, local-only WebView supplies the runtime;
it does not render the user interface. Preserve upstream licenses and provenance.

Required workflow: paste a PoB share URL or code, load its complete XML, inspect
and edit the build, recalculate with PoB, save locally, and export a compatible
code. Import preserves unknown XML fields, notes and settings. Support public
pobb.in, Pastebin and PoB Web links through explicit URL handlers.

Native pages: overview/offence/defence, interactive passive tree, skills/support
gems, equipment and custom item comparison, all exposed PoB configuration, full
calculation sections, notes, import/export and local build storage. Adapt desktop
interactions for touch without substituting approximate calculation formulas.

Use a new project directory only. Do not edit Forge's planner or installed apps.
Android 8+ is the compatibility floor. Package all calculation assets in the APK.
Internet is used only when the user imports a public link. Preserve offline
editing, saving, calculation and export.

Acceptance: load a real upstream build, obtain finite real PoB output, mutate
configuration/tree/equipment/gems and recalculate, export/reimport without losing
build data; compile and sign an installable APK. Track known parity gaps honestly.

Decision: native Android Views plus the bundled engine, instead of shipping a
website wrapper or rewriting PoB's mathematics. This prioritizes a real APK and
the established calculation engine with no third-party native UI dependencies.
