# feat(render): use supported native world actor definitions

## Purpose

Ordinary mapped Java entities previously skipped the bundled Bedrock client entity definitions. Resolve the target 1.26.51.1 definition beneath accepted packs and retain independent native animation lifetimes, materials, bone visibility and authoritative actor state. The bundled end crystal uses its authored rotation instead of a camera-facing approximation.

## Design constraints

Replace mapped Java appearance only when the selected native definition and active surfaces resolve. Preserve ordinary equipment and fallback behavior and keep actor graphs tied to their resource generation.

Prerequisites:

- viafabricplus-bedrock/0002-native-entities-and-skins.patch: Resolve inherited material depth predicates before selecting native actor occlusion policy.

- viafabricplus-bedrock/0008-share-native-actor-and-resource-runtime.patch: Use shared accepted resource and native actor lifetimes when publishing the culling snapshot.

- viafabricplus-bedrock/0016-render-server-player-costumes.patch: Resolve actor-local native definitions and complete material dependencies before caching occlusion requirements.

## Validation and remaining limits

`BedrockMinecartLoadTest` checks the load center and fuse expansion. A protocol 2259 Java replay used a chest cart with captured display fields and synthetic TNT and hopper carts. The hopper switched to a custom block, changed height, restored the hopper, then reused the saved height. The TNT load flashed and grew, then returned to normal on a fuse reset. Compare slopes, timing and audio on the native client.

Regression coverage includes `BedrockCatAnimationTest`, `BedrockEntityResourcesTest`, `BedrockWorldActorAppearanceTest`, `BedrockActorOcclusionTest`.

Current/older/current cat controls verify selected resources. Exact head timing, shadows, natural resting poses, sleeping lookup, and complete native animal appearance remain open.
Held items sample the native 7-cell block and sky maxima around the item pose origin; `BedrockHeldItemLightingTest` covers the maxima, default cells, and packing. Armor and first-person hand anchors remain unported.
Under an Iris shader pack, multitexture and multiplicative-tint layers are baked into one texture in the native mix order, so those actors no longer fall back to Java. `BedrockWorldActorAppearanceTest` covers the mix. Baked pixel parity and layers with mismatched dimensions remain unverified.

The [owning patch](0030-use-supported-native-world-actor-definitions.patch) retains implementation rationale and versioned evidence.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viafabricplus-bedrock/upstreamable/0030-use-supported-native-world-actor-definitions.patch#L6-L372)
