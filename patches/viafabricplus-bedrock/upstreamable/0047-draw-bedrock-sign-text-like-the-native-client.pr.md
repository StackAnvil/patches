Bedrock wraps a long sign line into the following rows. Java clips each line at the sign's width, so long Bedrock sign lines lost their ends and the lines below them sat too high. Bedrock also draws some faces at full brightness without an outline, and samples light for unlit text differently from Java.

Native evidence from the 1.26.60.5 Windows client, static analysis only:

- The sign renderer (`0x146a7f670`) lays out each face through `0x140e69dd0` with a budget of four rows. Words, spaces and line breaks are the units. A word that does not fit starts a new row, and a space that does not fit stays at the end of its row.
- A word as wide as the row fills the current row and continues on later rows with a hyphen (`0x140e6b010`, `0x140e6c4c0`). `0x140e6bbc0` adds no hyphen after a space, beside a hyphen, or beside wide script.
- The hyphen switch is a localization flag (vtable slot `0xd0`, `0x1404a28f0`). It starts on (`0x140498340`), and the language setter (`0x14049f470`) turns it off only for `ja_JP`, `ko_KR`, `zh_CN` and `zh_TW`.
- Rows are 89 units wide on standing signs and 60 on hanging signs.
- With `IgnoreLighting` set, the renderer skips the light tint. It draws the outline only when `HideGlowOutline` is clear.
- The light sample (`0x146bf7610`) reads half a texel below each level, so it blends levels L - 1 and L. Java reads the centre of level L, about 12% brighter at sky 15 and block 0.
- Every row is drawn with its own text call. Without `PersistFormatting`, the row callback (`0x146a94fe0`) does not carry the earlier formatting into the next row, so a wrapped row keeps only the codes that it contains. The code collector (`0x1407f8260`) stops only at a reset code, so a color code does not end bold or another decoration.

On Bedrock connections, the sign renderer now lays out each face this way with the client font. It reads the Java language setting as the game language for the hyphen switch. ViaBedrock marks faces without `PersistFormatting`, and their wrapped rows start again from the line's base style. Each code in such a row applies only its own change. Faces marked `viabedrock:full_bright` draw at full brightness. Other unlit rows move Java's lightmap sample onto the native texel boundary. Java servers keep Java's clipping.

Validation: unit tests cover wrapping at spaces with the shared four-row budget, hyphenation and its color, languages without hyphens, a long word after text, the hyphen exceptions, a word longer than four rows, wrapped rows with and without `PersistFormatting`, a color code that does not inherit bold from an earlier row, and the light shift for every level from 0 to 15, including the clamped level 0. The mixin targets were checked against the 26.3 bytecode. No in-game capture was taken.

Remaining limits: the Java components do not show a repeated code that changes nothing, so a continuation row that only repeats an earlier code loses it. Changing the language does not lay out an already cached sign again.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viafabricplus-bedrock/upstreamable/0047-draw-bedrock-sign-text-like-the-native-client.patch#L6-L77)
