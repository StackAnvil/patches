A Bedrock sign face with `IgnoreLighting` and `HideGlowOutline` shows its text at full brightness without an outline. Java glowing text always has an outline, so ViaBedrock sends such a face as unlit text, and on Bedrock servers it darkened with the light at the sign.

Native evidence from the 1.26.60.5 Windows client, static analysis only: the sign renderer (`0x146a7f670`) skips the light tint when `IgnoreLighting` is set and draws the outline only when `HideGlowOutline` is clear.

ViaBedrock marks these faces with `viabedrock:full_bright`. The add-on keeps the mark on the loaded `SignText` and draws those rows with full brightness on Bedrock connections. Java already omits the outline because the face has no `has_glowing_text`.

Validation: the add-on compiles against 26.3 and its tests pass. ViaBedrock's unit test covers the mark. No in-game capture was taken.

## Unlit light sampling

Native draw `0x146a7f670` reads the packed light at `0x146a809c0`. Light sample `0x146bf7610` samples half a texel below each level, so the light image blends `L-1` and `L`; the result is about 12% darker than Java at sky 15 and block 0, where Java reads the centre of level `L`.

`BedrockSignText.lightBetweenNeighbouringLevels` subtracts 8 from each packed light lane, moving Java's lightmap sample onto the same texel boundary. The add-on applies it to unlit Bedrock sign text and keeps full brightness for `viabedrock:full_bright` and glowing faces. `BedrockSignTextTest` covers every level from 0 to 15, including the clamped level 0.
