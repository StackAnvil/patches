This patch translates Bedrock sign text for Java. It resolves messages on both faces and preserves dye colors, formatting and lighting. Closing the editor without changes keeps the server’s translation keys, formatting and hidden lines.

## Display and editing

The Java editor sends four plain lines even when the player changes nothing. Compare them with the lines the player saw, including the filtered version when available. Send a copy of the sign and clear the old filter result only on a face the player edited.

The Bedrock 1.26.60.5 renderer carries colors across lines until `§r` if `PersistFormatting` is set. Dye replaces those colors. Formatting codes count toward the 512-byte limit. Java drops an incomplete final character at that limit.

The add-on reads `viabedrock:full_bright` and `viabedrock:persist_formatting` to preserve lighting without an outline and line formatting across wraps. Stock Java ignores these fields.

The Fabric renderer wraps both faces within four rows. It uses the client language for hyphenation and samples light between adjacent levels for unlit text. Java servers keep the usual clipping.

## Validation

- Compared the same signs in Bedrock 1.26.70.3 and Java against a local 1.26.71.1 server. Both displayed “Diamond” and “Fresh Apple” followed by “One each” on the next line.
- Closed the Java editor without changes and checked that the server kept both translated faces. Edited a plain line and a translated line, reopened the sign and checked the opposite face on the server.
- Checked dyed and undyed signs in game. Unit tests cover filtered text, hidden lines, color resets, split UTF-8 characters, unlit colors and both add-on fields.
- Renderer tests cover word breaks, hyphens, formatting across wraps and light levels 0 through 15.

## Limits

Static analysis established the half-strength tint on unlit faces and the two face flags. The renderer can substitute white in one graphics mode. Two global flags also affect the tint, and their conditions remain unknown. The add-on renderer handles the light sample between adjacent levels and wraps long lines.

A repeated formatting code that leaves the style unchanged can disappear on a wrapped row. A language change does not refresh cached signs.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viafabricplus-bedrock/upstreamable/0047-draw-bedrock-sign-text-like-the-native-client.patch#L6-L77)
