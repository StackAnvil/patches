# Honor authored locator bar geometry

Accepted packs can move, resize, or hide the locator inside the hotbar panel. The resolved rectangle controls the background, marker spacing and size, and height arrows.

The Bedrock 1.26.60.5 draw routine at `0x145745690` reads all four bounds from the HUD control. The patch body records the retained REA evidence. The add-on uses the shared layout solver and the dimensions of nine default hotbar slots.

The locator tests cover pack position, size, visibility and authored alpha changes, spectator state, and the default fallback. The authored control alpha scales the background and marker colors. No native pixel comparison was run. Background slice overrides, full HUD replacements and live hotbar dimensions remain open.
