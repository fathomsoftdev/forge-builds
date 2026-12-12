# Android source review and verification

Status: 0.5.0 development APK; Android screen/device acceptance is pending.
This document records source/test evidence, not a release certification.

## Findings addressed

| Finding | Change | Evidence |
|---|---|---|
| Native editing invented SocketGroup XML | Use PoB's actual Skill elements, active SkillSet and real serialized game/variant IDs | Test edits the captured XML and loads a Java-created group/base-level/quality edit into the real Lua engine |
| Read/gem mutations auto-selected another skill or weapon set | Read-only default in both Lua and JS dispatch | Reproduced failing read/toggle cases; corrected real-engine checks pass |
| Engine export dropped nested unknown data | Keep canonical XML and before/after engine snapshots; apply only changed known fields | Nested attributes/elements, duplicate deletion, replacement order, intentional attribute deletion and native-note preservation checks |
| Normalization duplicated or reordered legacy gems | Align normalized gems by original position; migrate inline skills; retain metadata | Missing variants, name-only IDs, inline sets and mixed legacy/modern duplicates reproduced and checked; actual reference export normalizes/reimports without changing Life |
| Failed load could be reported as success | Normalize legacy root explicitly; reject unsupported target before mutation; verify initialized PoB tabs/output | Invalid root/version requests leave the previous engine build usable |
| Incompatible equipment could clear the slot | Validate with ItemsTab:IsItemValidForSlot before mutation; return compatible slots | Invalid ring-to-boots equip rejected; existing boots retained; actual ring slots returned |
| Fatal runtime left the queue stuck | Cancel queue/current job and deadlines, mark unavailable, offer native restart | Source review and compilation; actual device failure/retry remains to exercise |
| Notes disappeared through build tools/saved-build reopening | Keep draft separately; persist before replacement/listing; merge drafts into native edits | Draft XML merge checks; actual native interaction remains to exercise |
| Added item could vanish if the follow-up dialog was dismissed | Export/persist the add before offering slot comparison/equip | Source review; actual dialog cancellation remains to exercise |
| Save failure was overwritten by success | Persist returns status; success text/callback requires a successful save | Source review; storage-failure device exercise pending |
| Windows ZIP member headers differed | Repack consistent portable member names before alignment/signing | Archive CRC and signature verification; header mismatch warnings removed |
| Android DOM does not implement compareDocumentPosition | Use DOM sibling traversal for ordering | JVM ordering/preservation checks pass; Android-specific source constraint checked below |
| Gem editing was hidden in a details menu | Visible Edit level / quality on ordinary gems; numeric fields and +/- controls; show base versus total | Native editing/metadata are checked through the bundled engine; phone controls pending |
| An open gem editor could target a newly imported build | Bind drafts to their opening build ID and revision | Negative JVM cases for imported/revised/copied build contexts |
| Generated skills offered edits that PoB overwrote | Expose source ownership and explain which equipment/passive controls levels | Item/passive source cases in the actual reference; captured CalcSetup.lua behavior checked |
| Moving gems must carry all saved fields | Context-bound swap/move of whole Gem nodes, active-set isolation and generated-group guards | Twelve focused JVM transfer regressions, including unknown nested fields and duplicate IDs |
| Undo could overwrite notes saved after a move | Require the current build ID, revision and complete post-move XML to match before restoring | Notes-after-move regression failed before the XML guard and passes after it |
| Fixed-size gem search results could be clipped by the keyboard | Full-window native picker with a weighted, resizing results list | Source/layout change and Android compilation; phone keyboard acceptance pending |
| Support search results lacked a type flag and displayed an active-skill subtitle | Pass the picker kind explicitly | Source fix; native display acceptance pending |

The independent reviewer performed read-only source review and reported the
material findings. Fixes were checked by the implementer with the tests above.
This is not a claim that Claude audited or approved this app.

The 0.2.0 presentation update also received a focused read-only review of the
intro lifecycle, imports/errors, API 26 calls and bounded drawing work. A minor
paint-state issue on rotation was identified: rebuilding the lettering reused
the skip hint's reduced alpha. Wordmark creation now resets that paint to full
opacity. Review found no material source blocker; it did not run a device.

Android's missing DOM method is visible in its
[API 35 source](https://android.googlesource.com/platform/prebuilts/fullsdk/sources/+/refs/heads/androidx-constraintlayout-release/android-35/org/apache/harmony/xml/dom/NodeImpl.java).
JVM DOM tests alone do not establish Android DOM compatibility; this finding is
one reason phone acceptance remains explicitly open.

## Verified workflow

The 0.5.0 item trade action uses the source PoB category helper and current
official trade2 metadata. The generic builder/checker pins leagues, items,
stat aliases and option IDs; 80 aliases share IDs and remain available to match.
Fourteen pure-Java regression groups cover complete-line matching, signed
values, range midpoints, local/global ambiguity, source kinds, alias dedup,
query schema, rare-name exclusion, unique/relic identity, budgets, corruption,
Unicode transport, allowlists, invalid numeric values and duplicate constraints.

Real-engine trade metadata checks cover all 20 reference items and prove that
search preparation preserves XML and calculated Life and rejects a wrong slot.
The separate production-query bridge validates 20 real item searches against
current official IDs and decodes the actual generated JSON/URLs. It reports
73 unambiguous, 13 choice and 25 unmatched modifier rows; unmatched rows are
not silently replaced with invented filters. Unique-name searches can proceed
without selecting modifier rows. Those results are in trade-verification.json
and trade-query-verification.json under build/ and the review package.

The official site returned its sign-in page for a generated rare-item URL and
preserved the entire q payload in the login redirect. Only that unauthenticated
handoff was observed; signed-in results, marketplace availability and Android
browser-return interaction are pending. The app has no listing fetch, whispers,
purchase actions, or trade credentials. Source-dialog/build/revision/request
guards stop stale search callbacks. A focused review moved both trade actions
inside scrolling content for keyboard and short-window access, and retained the
source category's Staff/Quarterstaff distinction.

The 0.4.0 source review found and addressed plain imports having zero crafting
limits, stale custom-item dialogs across imports, missing additional equipment
slots, narrow strip hit targets, undisclosed adjacent-line replacement and stale
assigned affix IDs. Catalogue/probe clones now obtain limits by PoB parsing;
ordinary imported items are never passed through Craft(). Inferred replacement
spans are limited to one line. Supported proven assignments update with the
edited tier. Unknown, grouped and special modifiers are kept. Base replacement
was deferred under the clarified modifier-tier scope.

`build/gear-verification.json` records real engine checks for source-derived
families/tier order and item-level gates, modifier/flag/implicit/augment
preservation, nonmutating preview, copy commit, original retention, actual Life
recalculation, canonical XML merge/reimport, Undo and source/slot/load expiry.
It also checks encoded ranges/variants, flat unique import limits, assigned
crafted IDs and rejection of inferred adjacent-line consumption. These checks
do not establish every affix's game crafting legality or full desktop parity.

The import review found dropped startup/busy intents, dismissed retry text,
unbound network completion, failed drafts automatically retried after an
unrelated restart, UI-thread name parsing, and oversized saved-state drafts.
The new serial request state and native sheet address those paths. Six input
normalization and eight request-state JVM regressions exercise the reusable
production classes. Large state uses private AtomicFile cache; actual Android
process-death/storage fault injection remains open.

Item art is source-checked offline and otherwise resolves by exact wiki file
identity with the pinned upstream redirect map. Native loading has two workers,
64 deduplicated pending identities, 256 KiB JSON / 1 MiB image limits, a 384px
decode bound, 4 MiB memory and 8 MiB private disk cache. Missing art retains a
named fallback. JVM checks constrain title encoding and redirect destinations;
device network/cache rendering is not recorded as passed.

`scripts/verify-jvm.py --live` exercises the production Java import/codec/XML
classes. The live reference imports 20 Items and 42 Gems. The engine integration
test boots the bundled original Lua/WASM, loads the captured Forbidden Rites
reference, checks independently captured Life 1824/ES 4023/Armour 20973, changes
configuration, toggles a gem, allocates/refunds a passive, equips/restores a
custom ring, rejects incompatible equipment, and exports/reimports. It also
loads XML edited by the native Java classes and passes an actual engine export
through the native preservation code before reloading it.

The gem editor obtains base level, base quality and available levels from PoB's
live gem/effect instances. Source ownership follows `src/Modules/CalcSetup.lua`
in the pinned Lua bundle: it creates source groups, sets the granted gem's
level, wipes/rebuilds that group's gem list and removes unmatched source groups.
Generated skills therefore explain their granting source instead of offering
base edits that will be overwritten. Ordinary gems use the existing native XML
reload/export/save flow. Tests change Purity of Ice base level/quality, check
the effective level and save/reimport both values. A separate ordinary Fireball
fixture verifies that changing base level changes actual spell damage and that
the result survives export/reimport. Its game/variant IDs come from the captured
`src/Data/Gems.lua` entry. Results are in `build/engine-verification.json`.

The socket tests also load a native whole-node support swap into the real
engine, export it, merge the export back through Java's canonical-XML code,
reimport, and restore the preceding snapshot. Distinct unknown metadata on
duplicate supports stays attached to the correct gem. The selected main group
remains 9 for the support swap and original reference calculations are restored
by Undo. JVM cases cover same-group reordering, cross-group movement, empty
groups, inline legacy sets, invalid indices and generated-source rejection.
PoB retains its own active-skill ordinal semantics when active gems are reordered.

The extra Java merge invocation initially exceeded this host's available commit
with the default GC/initial heap. The harness now uses a small initial heap and
Serial GC for its XML helper. The full suite passed with that test-only process
configuration; Windows memory settings and calculation formulas were not changed.

The 0.4.0 full run again reached the host's commit limit with the default V8
heap. It passed with `node --max-old-space-size=256 tests/engine.mjs`; the saved
result records exit code 0. The load adapter also collects released Lua objects
at build-load boundaries. The APK builder uses small initial heaps/Serial GC and
clears only verified generated class/dex directories before compilation.

The final art review moved uncached bundled decoding off the UI thread and
limited session negative caching to confirmed missing-file responses. Offline
or other transient failures can retry when a view is reopened.

The three public statistics are a limited independent comparison. Mutation
and roundtrip checks establish consistency for those exercised operations,
not full numerical equality with every desktop build or mechanic.

## Outstanding acceptance

- Fire/wordmark/smoke opening, tap-to-skip, disabled animations and landscape
  appearance on an Android phone. Pure Java timing/order checks pass.
- Android install/start, offline example and public-link import on a phone.
- Native layout/touch checks for tree, gems, equipment, configuration and calcs.
- Equipment board, tier/roll panels, planned copies, extra slots, narrow strips,
  image caching and Undo on a phone; import queue/retry, Share and large-draft restore.
- Direct gem controls, keyboard, invalid entries, Cancel and source explanations
  on a phone; actual background/import interactions while the editor is open.
- Icon socket layout, drag/drop, distant-group Move/Swap menu, Undo and the
  resizing search picker on portrait/landscape Android screens.
- Notes across navigation, saved-build reopening, app background/restore.
- Optional item dialog cancellation, failed load, and runtime retry on a device.
- Other share-site live routes and the known desktop feature gaps in parity.md.
- Find on trade controls, keyboard/rotation, remembered/custom league, browser
  sign-in/return, copied links and actual signed-in search results on a phone.

Local emulator testing is not recorded as passing. It exhausted host resources
and was stopped. No unrelated user apps, Windows memory settings or Forge
planner source were changed.
