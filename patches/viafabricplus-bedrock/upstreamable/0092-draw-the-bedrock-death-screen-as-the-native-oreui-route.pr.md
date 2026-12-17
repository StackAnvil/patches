# feat(ui): present the Bedrock death screen like the native client

On Bedrock connections, the death screen follows the Bedrock 1.26.60.5 OreUI `/gameplay/death` route. It keeps one lifetime per death, follows the native stages and respawn retries, stays above server forms, and draws the native layout. Java draws the screen if the OreUI bundle fails to load.

## Lifetime and respawn

Late death reasons and visibility-rule changes update the existing death screen. It keeps its button deadline and confirmations. A later death or replacement connection starts a fresh lifetime. Local-player reason updates are dispatched after the main-thread handoff, before Java searches its world entity index.

Manual actions, automatic GUI entry, and combat-kill packets share a pending respawn attempt. The client sends once, waits 500 milliseconds, then retries every second while the same death route remains active. Late timer delivery starts the next wait from delivery. Java screen re-entry keeps the pending screen and disables both actions. Becoming alive, leaving the route, or replacing the player or connection cancels retries.

The widgets follow the native keyboard and mouse stages: the reason after 500 milliseconds, then Respawn and Game menu, or Exit world above Spectate world in hardcore. Escape and the back mouse button open the game menu once the buttons show. Closing the menu returns to the retained screen without restarting its delay. A pending respawn hides the content and shows the native progress text.

## Server forms

A server form that arrives while the local player is dead no longer replaces the death screen. The form opens once the player is alive and Java's terrain screen has closed. Previously the form stopped the pending respawn timer, and closing it rebuilt the death screen without its reason. Both presentations wait: authored native forms and the Java dialogs that present ordinary forms. A newer form replaces the held one, and a close-form request drops it. Containers keep their Java behavior because the server shares their open state.

## Evidence

- The original OreUI controller supplies the timer and reason-lifetime rules. Nine isolated executions cover stage transitions, late callbacks, route cancellation, and reason updates in normal and immediate modes. The fixture supplies hooks, commands, queries, routing, and virtual time. It does not execute native network actions or rendering.
- The native gameplay route selector returns the death route while the player is dead, before bedtime, data-driven forms, block actors and trading. The respawn listener recomputes the route, so a waiting form appears after respawn.
- The layout, typography, colors, stage classes and transitions come from the original gameplay bundle, read as data. The death reason uses `FormattingCodes` with the classic palette, where each color code also sets a shadow. The add-on registers `viabedrock:native_death_text_v1`, so ViaBedrock's [native death text](../../viabedrock/upstreamable/0112-retain-native-death-text.pr.md) reaches the screen.
- The local player tick calls die at zero health, and the router then selects the death route. Java has no `screen_animations` video option, so the add-on uses the animated schedule.

The patch body gives the addresses, file names and digests.

## Validation

- `BedrockDeathScreenUpdatesTest`: stage timing, widget rebuilds, hardcore order, progress text, menu re-entry, and holding a form through death and terrain loading.
- `BedrockDeathScreenTextTest`: palette colors and shadows, reset, literal unknown codes, obfuscation, bold and italic removal, whitespace collapsing, and non-breaking boundary spaces.
- `BedrockDeathScreenMotionTest`: overlay fade and background shrink, the 400 ms secondary delay, return from the game menu, respawn progress, and the schedule without screen animations.
- `BedrockDeathScreenViewTest`: the 3:5:2 layout, button hit boxes, gradient colors, and the native scale-2 viewport for a 1280x720 window.
- `OreUiAssetsTest`: OreUI language lookup with the `en_US` fallback.

Installed direct and ViaProxy controls cover immediate and manual requests, late reasons, duplicate input, pending screen re-entry, and cancellation. The previous client sent an extra immediate request about 50 milliseconds after the first when a late reason arrived. The corrected client keeps the initial wait on both routes.

A paired 1280x720 capture compared the native client and the add-on in the same world after `/kill`. The native buttons measure 316x42 pixels (158x21 GuiData units at scale 2). The add-on draws them at the same width, and Respawn sits where the 3:5:2 layout puts it. Clicking Respawn at the native position respawns the player.

## Remaining limits

- Authoritative server respawn, exact native network timing, and early-join admission with transient zero health are unverified.
- Gameface's own gradient interpolation has not been checked.
- The Screen animations setting follows the shipped bundle with the option off, but no native capture with the option off confirms it, including the 400 ms secondary delay.
- The gamepad layout, input legend, narration, the HUD behind the route (it keeps Java's GUI scale) and the immediate-respawn wrapper are not reproduced.
- Behind Java's game menu, the death background is not drawn.
- The dialog, native-form and mixin hooks need a running client to test.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viafabricplus-bedrock/upstreamable/0092-draw-the-bedrock-death-screen-as-the-native-oreui-route.patch#L10-L179)
