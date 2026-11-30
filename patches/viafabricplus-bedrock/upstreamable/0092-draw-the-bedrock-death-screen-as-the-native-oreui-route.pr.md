# feat(ui): draw the Bedrock death screen as the native OreUI route

On Bedrock connections, the death screen now looks like the Bedrock 1.26.60.5 OreUI `/gameplay/death` route. Java's `DeathScreen` stays in place, with its stage timer, actions and retained lifetimes from [0042](0042-retain-bedrock-death-screen-lifetimes.pr.md), and its server-form ordering from [0048](0048-keep-the-bedrock-death-screen-above-server-forms.pr.md). Only drawing and pointer input change. Java draws the screen if the OreUI bundle fails to load.

## Evidence

The layout, typography, colors, stage classes and transitions come from the original gameplay bundle, read as data. The patch body gives the script and stylesheet names, the script SHA-256 and each value. The death reason uses `FormattingCodes` with the classic palette, where each color code also sets a shadow. The add-on now registers `viabedrock:native_death_text_v1`, so ViaBedrock's [native death text](../../viabedrock/upstreamable/0112-retain-native-death-text.pr.md) reaches the screen.

Earlier REA findings in 0111 and 0048 already settle when the route opens: the local player tick calls die at zero health, and the router then selects the death route. This patch adds one REA lookup, the registration of the `screen_animations` video option. Java has no such option, so the add-on keeps the animated schedule that 0042 already uses.

## Validation

- `BedrockDeathScreenTextTest`: palette colors and shadows, reset, literal unknown codes, obfuscation, bold and italic removal, whitespace collapsing, and non-breaking boundary spaces.
- `BedrockDeathScreenMotionTest`: overlay fade and background shrink, the 400 ms secondary delay, return from the game menu, and respawn progress.
- `BedrockDeathScreenViewTest`: the 3:5:2 layout, button hit boxes, gradient colors, and the native scale-2 viewport for a 1280x720 window.
- `OreUiAssetsTest`: OreUI language lookup with the `en_US` fallback.
- The existing `BedrockDeathScreenUpdatesTest` and `BedrockDataDrivenStyleTest` still pass.

A paired 1280x720 capture compared the native 1.26.60.5 client and the add-on in the same world after `/kill`. The native buttons measure 316x42 pixels (158x21 GuiData units at scale 2). The add-on first drew them in Java's scale-3 units, 1.5 times larger and higher on screen. It now draws them at the same 316-pixel width, and Respawn sits where the 3:5:2 layout puts it for each client area. Clicking Respawn at the native position respawns the player.

## Remaining limits

- Only button size and placement were compared. Glyph pixels, the gradient and the death camera behind the route have not been compared. Gradient interpolation uses premultiplied alpha, as the CSS specification requires. Gameface's own interpolation has not been checked.
- The default of the screen animations option is not established, and the animations-off schedule is not drawn.
- The gamepad layout, input legend, narration, the HUD behind the route (it keeps Java's GUI scale) and the immediate-respawn wrapper are not reproduced.
- Behind Java's game menu, the death background is not drawn.
