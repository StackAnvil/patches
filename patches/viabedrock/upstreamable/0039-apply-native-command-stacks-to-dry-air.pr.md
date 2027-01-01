# Native biome and command fog

## Purpose

Apply world-resolved air, water, lava, and powder snow fog through the matching version-4 core fog payload.
Commands take priority over the camera biome and pack-defined data defaults. Empty commands retain base resources.
Like native, the biome layer averages 27 samples around the camera by weight, and air fog moves 1% toward its target each frame.
Entering water starts the pack's timed `transition_fog`. Water fog shortens with depth and caps at a shorter submerged fog distance.

## Design constraints

Keep snapshots and End sky textures with their connection. Reject callbacks from retired generations.
Apply Overworld clock modulation before the existing vision, void, and camera modifiers. Water and lava fog skip it, as paired native frames show at midnight.
Retain Java's status-effect distance paths. Spectators skip lava and powder snow fog, as in native.

An admitted living Ender Dragon caps distance at 100 blocks or the effective render distance.
Death restores ordinary settings. Boss bars do not own this lifetime.
Use the licensed world-selected End sky texture beneath server overrides. Retire GPU resources on the client executor.

## Validation and remaining limits

Native 1.26.60.5 / BDS 1.26.60.6 controls establish base fog, command priority, dragon lifetime, and sky color multiplication.
Prior direct and ViaProxy controls cover these paths and shutdown.
Native Fancy controls also expose missing night modulation for custom fog colors.
`BedrockFogTest` checks day, midnight, and twilight vectors, dimension boundaries, dragon policy, and the per-frame blend.
`FogStackTest` (in `libs/bedrock-environment`) checks weighted biome samples and transitions, the zeroed fill without a data default, command precedence, and mixed distance units.
`FogFrameTest` (in `libs/bedrock-environment`) checks per-medium smoothing, transition timing, depth scaling, and medium-change snaps against the REA-derived formulas.
Focused tests and the complete four-project build pass.
Fresh direct and ViaProxy renderer samples match native day, midnight, night-vision, and fixed twilight RGBA within 0.00001.
Both recordings exit normally.

Fluid fog, transitions, depth, and the submerged cap rest on static REA evidence without native underwater captures.
Rain blends the native air and weather stacks by the Weather+0x4c writer at `0x145ad0a70`; `BedrockFogTest` covers the weight and blend.
Dry Overworld air applies the native directional sunrise tint after the fog blend, with the 0.35 tint and 0.9 shade cutoffs, and fades both with weather. `BedrockFogTest` covers the direction, rain fade and night cutoff.
Other status effects and End sky sampling remain open.
The [owning patch](0039-apply-native-command-stacks-to-dry-air.patch) retains implementation rationale and native evidence.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viafabricplus-bedrock/upstreamable/0039-apply-native-command-stacks-to-dry-air.patch#L6-L233)
