<!-- full-pr-body -->
Transparent red disappeared from emissive models. Opaque samples stayed fully bright, and a flat model could disappear when viewed from behind.

Resolve the built-in material states before the pack's own definitions so custom materials inherit the same behavior. Use the texture's alpha to mix unlit and lit colors. The viewer keeps its own scene lighting and doesn't try to reproduce unrelated shader effects.

I checked 24 materials on single faces, mirrored faces, rotated models and empty controls in Bedrock 1.26.70.3. The client drew both sides for `entity_alphatest` and only one for `entity_alphatest_one_sided`. Its glow overlays needed an earlier layer at the same depth.

Across 168 emissive samples, interpolation between the native unlit and lit references predicted each channel within one byte. Emissive cutouts hid transparent black. The invisible variants for endermen, spiders and phantoms showed only alpha 1 through 254.

The browser tests check lighting, face visibility, inherited state changes and depth against the same actor. All 40 browser tests passed in the full stack.

Created with GPT-6.3-Astra in Codex.
