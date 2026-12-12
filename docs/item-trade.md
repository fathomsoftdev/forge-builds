# Item trade search

User flow: Gear → item → Find on trade → choose league / review filters → Open
trade search. The app opens a fixed official HTTPS PoE2 URL in the device browser.
GGG handles account sign-in and transactions. Copy search link is explicit.

`engine/trade.lua` reads the equipped item and reuses the original PoB category
helper. Preparing metadata does not change items, skills, weapon selection,
calculations or XML. The native sheet binds its source dialog, build ID,
revision and request serial. Closing the source or importing another build
invalidates pending work.

`TradeCatalog` loads current official source captures off the UI thread and
indexes full stat templates. `TradeSearch` matches the same source category,
preserves all text aliases, requires an explicit local/global choice, and
returns no guessed inverse or unsupported ID. A single placeholder carries its
signed value; a pure flat range uses the upstream helper's documented midpoint.
Other multi-variable matches are presence-only. The user can clear or lower
minimums; uncommon unmatched modifiers remain visible for editing on the site.

Rare/magic random names are excluded. Unique names and base types are checked
against the official item catalogue. A supported category allows broadening
beyond the base. League is visible and remembered; known source URLs can infer
it, and another league name can be supplied. Budget currencies and listing
statuses come from the official options. Duplicate stat IDs, unknown option IDs,
nonfinite values, inverted limits and negative budgets are rejected.

Source snapshots: docs/trade-sources/{leagues,items,stats,filters}.json and
captures.json, retrieved from `https://www.pathofexile.com/api/trade2/data/…`.
The hash-pinned dataset contains 6 league IDs, 3,901 item rows, 8,317 stat text
rows / 8,237 distinct IDs and 57 filter definitions. Alias IDs legitimately
repeat with different text. Game metadata belongs to Grinding Gear Games.

`scripts/prepare-trade-data.py` generically builds the four runtime files and
`trade-data.lock.json`; `--check` is offline and makes no changes. `--refresh`
is an explicit bounded retrieval of the four official endpoints. The APK builder
checks the lock. The original schema/URL handoff is visible in the pinned Lua
TradeQueryGenerator/TradeQuery/TradeQueryRequests source from runtime 0.23.0.

Verification: 14 JVM groups, 20-item real-engine metadata/preservation checks,
and a production Java query bridge using the actual official catalogues. A
generated rare search reached the official login gate with q retained, recorded
without account tokens in search-handoff.json. Logged-in listing results and
native phone controls remain unobserved. No marketplace prices, availability,
account access or full numerical/build-adviser parity is claimed.
