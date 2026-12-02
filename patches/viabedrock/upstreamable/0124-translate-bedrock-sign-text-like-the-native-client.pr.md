ViaBedrock translated Bedrock sign faces with Java's simpler sign model. This matches the 1.26.60.5 client in four places: formatting colors on undyed signs, the 512-byte text limit, unlit text brightness, and two face flags that Java cannot express.

Native evidence from the 1.26.60.5 Windows client sign renderer (`0x146a7f670`):

- Undyed (black) signs, glowing or not, show formatting colors, and with `PersistFormatting` a color carries to the next line until `§r`. Dyed signs draw all text in the dye color; `§e` on a blue sign stays blue. Checked in game against a local BDS with signs loaded from a structure.
- Text longer than `0x200` bytes is copied into a `0x200`-byte buffer before wrapping. Formatting codes count toward the limit.
- With `IgnoreLighting` off, a colored row gets the tint `(0.5, 0.5, 0.5, 1)` (`0x14f0feab0`) times the light color (`0x146bf7610`). `UIText.material.bin` multiplies the glyph and vertex color by `TintColor`.
- The flags sit at face offsets `0x150` (`IgnoreLighting`), `0x151` (`HideGlowOutline`) and `0x152` (`PersistFormatting`). The row callback (`0x146a94fe0`) carries active formatting into the next row only when `PersistFormatting` is set.

Changes:

- Keep component colors while the sign color is black, and fill only uncolored text with it. Dyed signs keep the existing behavior.
- Keep the whole characters within the first 512 UTF-8 bytes. The native client cuts raw bytes, so a character split at the limit is dropped.
- Halve every text color on faces that do not ignore lighting. Glowing faces keep full colors.
- Add `"viabedrock:full_bright": true` and `"viabedrock:persist_formatting": false` to the Java face for those cases. Vanilla Java clients ignore unknown sign text fields. The ViaFabricPlus Bedrock add-on reads both.

Validation: unit tests cover an undyed sign with `§c`, a carried color and a reset; a dyed sign with `§e`; the cut after 170 `§a` codes and `ab`, including a split two-byte character; halved colors on unlit undyed and blue signs; and both new fields. In game, the undyed and dyed signs match the native screenshots. The brightness change and flags were checked by static analysis only.

Remaining limits: the renderer checks two global render flags (`0x1528da498`, `0x1528da486`) before it applies the tint, and in one graphics mode it uses white instead of the light color. Static analysis did not resolve either case. The light sample also lands between levels L - 1 and L, while Java reads level L; only the client renderer knows the light level, so the [add-on sign patch](../../viafabricplus-bedrock/upstreamable/0047-draw-bedrock-sign-text-like-the-native-client.pr.md) corrects that and wraps long lines like Bedrock.
