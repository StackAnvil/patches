<!-- full-pr-body -->
A texel with alpha 127 showed up on `entity_alphatest` in the viewer. An opaque entity could lose a texel with alpha 1. Both used the same ten-percent cutoff.

Use the resolved material defines and fall back to built-in names for packs without material files. The browser test switches textures and materials on one actor and waits for the canvas to finish loading each texture before it compares the result with a hidden bone. It covers inherited material flags, including adding `MULTI_COLOR_TINT` and removing `ALPHA_TEST`.

I checked the [entity material choices](https://learn.microsoft.com/en-us/minecraft/creator/documents/introductiontoaddentity?view=minecraft-bedrock-stable) with a 24-step TGA alpha ramp in Bedrock 1.26.70.3. Plain, one-sided, glint and armor stand cutouts switched at 128. Change-color and multicolor cutouts drew alpha 1, and opaque entity materials drew alpha 0. Blending preserved low alpha even on materials with `ALPHA_TEST`. In particular `entity_custom` matched `entity_alphablend` for every sample below 128. The test compares normal and additive blends and checks that removing blending restores the cutoff. Emissive lighting and tint reproduction are outside this change.

I temporarily restored a nonzero cutoff on opaque materials and confirmed that the check failed on `entity_nocull` with alpha zero. With the fix, the standalone Gradle build, TeaVM and TypeScript builds, and all 36 browser tests passed.

Created with GPT-6.3-Astra in Codex.
