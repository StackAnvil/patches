## Purpose

Bedrock and Java number boss bar colors differently. ViaBedrock forwarded the Bedrock index after clamping it to 0..5, so a Bedrock Ender Dragon (purple, 5) showed Java's violet bar, and a Wither (rebecca purple, 6) fell back to Java's pink bar.

## Evidence

- The 1.26.60.5 client builds its boss color map at `0x144b583f0`: 0 pink (0.953, 0.545, 0.667), 1 blue, 2 red, 3 green, 4 yellow, 5 purple (1, 0, 1), 6 rebecca purple (0.4, 0.2, 0.6), 7 white. Unknown values use purple.
- A native client joined to a BDS 1.26.66.1 world received color 5 for the dragon and 6 for the Wither, and drew (236, 0, 236) and (94, 47, 142): the gray bar's top row (236) times each tint.

## Limits

Java draws fixed bar textures, so the mapped bars differ from the native tints in shade. Matching the pixels would need the client to tint a gray bar.
