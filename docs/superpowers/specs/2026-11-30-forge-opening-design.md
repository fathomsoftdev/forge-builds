# Forge opening and blacksmith theme

User brief: a darker blacksmith feel; fire appears on opening, says **Forge your
future**, then the words disappear in smoke. This is an authorized refinement of
the existing native Android app, with the visual sequence explicitly supplied.

Use soot-black/iron surfaces, warm copper accents, bone text and restrained gold.
Retain readable body typography and meaningful gem/modifier colours. Add a flame
and anvil launcher mark. The builder chooses a quiet, approximately 4.6-second
intro: ignition, readable words, letter fragments rising into smoke, reveal app.
Tap anywhere to skip; respect Android's disabled-animation setting. Show it on
normal fresh launches, not when importing a shared build or resuming the app.

Approach: Android Canvas for the animation and glyph dissolution, a generated
transparent flame texture for fire detail, and native theme/drawable changes for
the workshop. A movie would add decoding/size and hinder responsive framing;
a visible web intro would conflict with the native UI requirement. The existing
hidden calculation runtime remains separate and starts during the intro.

Animation resources are bounded and released on detach. App navigation and
engine readiness remain independent of intro completion. No audio is introduced
without a sound request. No calculations, imports or saved XML formats change.

Acceptance: fire precedes the text; text stays readable before disintegrating;
the smoke clears into the working app; skips and reduced motion finish promptly;
normal resume/import does not replay; interface and system bars share the iron
palette. Verify frame/timing logic, inspect artwork, compile/sign a new APK and
deliver it through the established phone transfer route. Device visual acceptance
remains separate from JVM/build checks.
