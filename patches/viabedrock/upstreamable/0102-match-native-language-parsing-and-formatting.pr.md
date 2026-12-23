# Native language parsing and formatting

The text path previously used a generic language parser and formatter.
It lost native key folding, raw byte identity, whitespace, and argument semantics.
ViaBedrock uses CubeConverter’s byte parser and formatter for resource text and early disconnect messages. ViaBedrock retains the language lookup cache.
A file replacement invalidates its parsed cache. Existing text snapshots retain their own tables.

The existing accepted English source policy stays in effect.
Locale acquisition, language registration and selection, full asset-provider ownership, and visible parity remain separate work.

Fresh original 1.26.51.1 controls cover 1,099 parser cases, 6,689 lookup cases, five cache transitions, 752 formatter cases, and 777 fallback cases.
Another 780 compositions run the real parser, map/cache lookup, and formatter on the same table without a supplied lookup result.
All ten focused checks pass without skips. Restoring the old parser and three deliberate regressions fail behavioral assertions.

The probes supply declared raw files, controlled tables, argument vectors, and allocator, CRT, and single-thread lock boundaries.
They do not establish full native locale, provider, client, or rendering ownership.
The NBT scalar prerequisite supplies the lossless byte/string bridge.


The existing cache-concurrency test now supplies actual file bytes to the new reader.
A fresh native control confirms its trailing value space. The test retains all reader-count, table-identity, and immutability assertions.

The combined build includes the newer ticked actor-motion replay changes.
It passes 2,666 tests, with 163 optional skips and no failures or errors.
All 105 core and 38 client patches replay. All ten new language tests run without skips.
Eleven packaged tests pass, including content-cache concurrency, with eleven verified production class origins.
All 1,427 core classes match the embedded add-on and proxy copies. All 1,143 production client classes match the add-on.
Build outputs match the relevant packaged classes after standard build-token replacement.

The ordinary BDS 1.26.51.1 route passes all three cooking families and same-world reconnect.
All final cooking counts match. The active integration copies use the current add-on, and normal cleanup stops the private display.
This route does not establish native authored-screen acceptance or pixels.

The primary-name integration test compares the selected-definition producer through current text resources with 1,182 original native cases.
Ordinary, component and written-book methods cover custom-name types, append data, malformed UTF-8 and defined zero-count stacks.
A simplified formatter in the first control disagreed on missing arguments. The control now composes the original native language formatter.
The Java producer passes with the existing language implementation.
A second test verifies retained definitions and lazy source acquisition.
Native receiver fields and locale lookup remain supplied. Full locale and registry lifetime are not established.

## Integer description formats

Shulker remainder text uses raw language lookup followed by a length-aware integer printf operation.
It preserves NUL and invalid UTF-8 bytes and handles integer signs, radix, width, precision, padding, positional arguments and native integer length modifiers.
It does not use language-token substitution for printf text.
Native precision zero retains a zero digit, and unsigned conversions honor sign flags.
The Java formatter matches 810 original integer-format controls and the 18 remainder-format overrides in the shulker matrix.
The native formatter's Microsoft-specific `I32` diagnostic reaches an unresolved native/CRT path; it does not provide a verified result.
That extension is outside the implemented format grammar.

## Nested rawtext arguments

Translations inside rawtext `with` arguments now receive the parent's lookup in chat, titles and item rawtext. Lifeboat sends `death.attack.mob` with a nested `entity.skeleton.name`, which previously stayed a raw key. A unit test covers the nested key and keeps a literal text argument untranslated. This part depends on the item rawtext resolver from 0028.
