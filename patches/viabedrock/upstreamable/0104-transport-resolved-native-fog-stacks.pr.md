## Fog transport and client transitions

Publish commands, biome settings, and pack-defined defaults through `viabedrock:fog` payload version 4.
Each complete distance setting carries its optional `transition_fog`.
Empty commands retain world resources. World changes replace the entire snapshot.

## Design constraints

Commands take priority over biome settings, then data defaults, separately for each medium.
Resolve inherited legacy bindings before transport. Clearing legacy bindings exposes modern biome fog again.
Seed the data-default layer from native 1.26.60.5's compiled distances and let the world's default entry override their colors.
Preserve fixed and render-relative distances. Partial color-only definitions retain their registry role.
Publication requires join completion and channel registration, including late registration.
Core, proxy, and client distributions must share the version-4 payload contract.

## Validation and remaining limits

Native 1.26.60.5 and BDS 1.26.60.6 controls establish command precedence and red 32-block End fog.
Fresh direct and ViaProxy runs match native Fancy air colors and distances for legacy inheritance, replacement, and modern fallback after clearing.
Prior direct and ViaProxy controls cover commands, removal, empty commands, and dragon state changes.
`FogStorageTest` exercises pack-to-snapshot composition and replacement, including the compiled defaults under water-only and color-only default entries. Codec tests protect malformed payload boundaries.

Exact sky pixels, biome blending, combined vision effects, other render modes, fluids, and weather remain open.
The [owning patch](0104-transport-resolved-native-fog-stacks.patch) retains the rationale and versioned evidence.

## Suggested verification

Push two fog settings, remove the top one and sample the transition. Check that the previous setting becomes active again.

## Local regression coverage

Run `FogFrameTest`, `FogStackTest` and `SubmergedDimTest` in `libs/bedrock-environment`.
