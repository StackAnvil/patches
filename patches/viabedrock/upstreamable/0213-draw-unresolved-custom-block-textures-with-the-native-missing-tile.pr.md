## Purpose

Draw a custom block whose texture does not resolve the way the native client does, with the vanilla `textures/blocks/missing_tile` sprite. Before this change, such a block produced no visual and fell back to `info_update`, which Java draws as coarse dirt.

## Design

- `CustomBlockTextures.resolve` returns the sprite when a texture name has no `terrain_texture` entry or names an absent image.
- A server pack's own `textures/blocks/missing_tile` wins over the bundled copy.
- Names with a vanilla Java sprite (mushroom skins, obsidian) keep that sprite.
- The built-in resource bundle carries the sprite from the newest versioned vanilla pack (`vanilla_1.21.90` for 1.26.60.5), read through `JsonUiProgram.builtinFile`.

## Validation

- A paired capture on BDS 1.26.66 placed two custom blocks: one whose texture has no terrain entry, and one whose entry points at a missing file. The native 1.26.60.5 client drew both with `missing_tile`, not the magenta and black `textures/misc/missing_texture`. The patched Java client draws the same sprite.
- `CustomBlockMissingTextureTest` covers both unresolved cases, a server pack override and the vanilla Java sprite names.

## Limits

- An image that is present but cannot be decoded still uses Java's missing sprite. No native capture covers that case.
