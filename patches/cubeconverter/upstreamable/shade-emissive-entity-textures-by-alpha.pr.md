<!-- full-pr-body -->
Transparent red disappeared from emissive models. Opaque samples stayed fully bright, and a flat model could disappear when viewed from behind.

Resolve the built-in material states before the pack's own definitions so custom materials inherit the same behavior. Use the texture's alpha to mix unlit and lit colors. The viewer keeps its own scene lighting and doesn't try to reproduce unrelated shader effects.

I compared the supported states and parent names for all 233 built-in entity materials with Bedrock 1.26.70.3. On 72 materials I also checked single faces, mirrored faces, rotations and empty controls in game. All 576 visibility checks matched. The client drew both sides for `entity_alphatest` and only one for `entity_alphatest_one_sided`. Its glow overlays needed an earlier layer at the same depth.

Across 168 emissive samples, interpolation between the native unlit and lit references predicted each channel within one byte. Emissive cutouts hid transparent black. The invisible variants for endermen, spiders and phantoms showed only alpha 1 through 254.

Resolve each material ID when the controller selects it, including IDs without an actor alias. Equal-depth passes reuse the depth offset of the matching geometry and face group.

The browser tests check paired dissolve and emissive passes, direct material selection, midpoint lighting, face visibility, inherited state changes, depth-only passes and the opacity of explicit and default source-alpha blends on the same actor. All 49 browser tests passed on both the isolated PR and the combined patch stack. Both Java builds and the API check passed.

Created with GPT-6.3-Astra in Codex.
