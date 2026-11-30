# Honor authored locator bar geometry

Accepted packs can move, resize, hide, or restyle the locator inside the hotbar panel. The resolved rectangle controls the background, marker spacing and size, and height arrows.

The Bedrock 1.26.60.5 draw routine at `0x145745690` reads all four bounds from the HUD control. The native image loader at `0x1400ed150-0x1400ee041` applies the `nineslice_size` and `base_size` fields of `textures/ui/locator_bg.json`. The patch body records the retained REA evidence. The add-on uses the shared layout solver and the dimensions of nine default hotbar slots.

The locator tests cover pack position, size, visibility, authored alpha and background slice changes, the built-in 12x5 `[5, 1, 5, 1]` metadata, uniform and invalid slice forms, spectator state, and the default fallback. The authored control alpha scales the background and marker colors. No native pixel comparison was run. Full HUD replacements and live hotbar dimensions remain open.
