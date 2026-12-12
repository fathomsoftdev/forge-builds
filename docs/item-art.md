# Item artwork

The bundled catalogue contains 19 unchanged PNGs (810,509 bytes) mapping to 21
exact names. All 20 reference item rows / 19 distinct primary lookups have art.
`item-art.lock.json` pins the index, source API captures, upstream redirects and
every packaged byte. `scripts/prepare-item-art.py --check` verifies them offline.
The generic collector takes item metadata, derives exact unique/base identities,
applies only pinned upstream redirects, and requests MediaWiki imageinfo in
batches of at most 50. It does not guess an art URL from a similar item name.

Source code: pinned PoB Web `item-images.ts` and `item-icon-map.json`, commit
ee33ce63920f23e634cc30e37d8ad339244dbf34. Source image identities/URLs and captured
responses are under `docs/item-art-sources`. Original game art belongs to
Grinding Gear Games; PoB Web's MIT code licence does not grant artwork rights.

The source-checked index SHA256 is
`2f7802fc0940d44db815ddd9575cec223337459d1a1c275467effb546e9d9e9f`.
The lock SHA256 is
`5d56724ed4f363528e68743a4122142124072f084737d92701de89f4b34f84d2`.

For other imports the native loader uses that same exact-name file-title rule
and the complete pinned redirect map. It checks the returned file identity,
restricts HTTPS API/image redirects to www.poe2wiki.net, caps response sizes and
decodes at no more than 384px. Two workers, 64 pending names, 4 MiB bitmap cache
and 8 MiB private file cache bound the work. Unknown custom unique names use a
source base identity. A confirmed missing file leaves a readable text fallback
for the session; transient/offline failures can retry when a view is reopened.
Uncached bundled images also decode on the workers. Build calculation works
without art.

The offline reference source bytes and source-route tests passed. Native image
rendering, on-device networking/cache and touch acceptance remain unobserved.
