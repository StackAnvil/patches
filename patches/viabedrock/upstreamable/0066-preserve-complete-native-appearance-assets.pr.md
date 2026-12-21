# fix(models): export complete asset pairs and empty item fallbacks

## Purpose

Java rejects a select model with no cases. Emit minecraft:empty when no geometry was converted and preserve selectors for actual alternatives. Only export complete geometry/texture pairs and bind their particle sprite so Java does not bake dangling texture references.

## Design constraints

Export geometry/texture pairs only when their active resources resolve. Preserve vanilla fallbacks and owner-specific attachable bindings. Share immutable compiled geometry while keeping variant bindings and connection lifetimes separate.

## Validation and remaining limits

Regression coverage includes `CustomItemTextureResourceRewriterTest`, `ItemModelResourceRewriterTest`, `ModelResourceAssetsTest`.

Semantic conversion and recorded equipment controls cover supported variants. Additional binding forms, equipment lifecycles, and complete appearance remain unverified.

The [owning patch](0066-preserve-complete-native-appearance-assets.patch) retains implementation rationale and versioned evidence.

Actor conversion retains pairs reachable through declared render controllers.
Equal stable query reads over equally sized arrays select corresponding geometry and texture entries.
Independent and random selectors retain independent combinations. Unknown controllers and unsupported expressions retain the conservative fallback.
The four captured OneBlockOnline furniture-preview actors each retain 720 pairs instead of 518,400.
The Java display resolves each geometry and texture by its first alias. The exporter uses that same alias when several names point to one asset.
Tests cover shared geometry, shared textures, paired properties, independent queries, random expressions, and unresolved controllers.
A CubeCraft lobby replay on protocol 2259 confirmed that Java feel shows the game banners. The converted pack keeps all 13 texture choices for the shared geometry.
A private conversion fixture processes all 867 captured actors within a 2 GiB heap.
It emits 4,068 model selections. Each preview emits 719 models and reports one unresolved source pair from the captured packs.
The rebuilt live retry loses NetherNet transport before conversion. Live admission and complete native actor appearance remain unverified.
Entity and attachable models whose fitted scale overflows to infinity are omitted, so converter metadata and Java display transforms stay finite; regressions cover cube widths of 3e38 in the full stack.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/upstreamable/0066-preserve-complete-native-appearance-assets.patch#L7-L224)
