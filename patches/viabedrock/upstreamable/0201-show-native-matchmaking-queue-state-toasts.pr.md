# Show the native matchmaking queue toasts and popup

`ClientboundMatchmakingState` (protocol 2225, packet 353) now decodes its state, destination name and optional
triggering-player fields. Each state shows the native `matchmaking.toast.*` text through the native toast presenter.
While the player is in queue, a frontend that confirmed the UI program shows the native queue popup instead, with its
elapsed time, and can leave the queue with `ServerboundMatchmakingCancel` (packet 356).

## Native evidence

- The state dispatch `0x146bb5280-0x146bb6ba7` formats the `matchmaking.toast.*` keys. The in-queue handler
  `0x1421f7810` stores the in-queue text and restarts the queue clock instead of showing a toast.
- `MatchmakingToastPresenter` (`0x1402131c0`) shows toast type 22 (`matchmaking_popup`) while in queue and removes it
  for any other state. The toast controller shows the non-touch panel for keyboard and mouse and the whole seconds since
  the clock start as MM:SS (`0x14523fe92`).
- The `button.matchmaking_exit` handler (`0x145292ac0`) sends the empty `ServerboundMatchmakingCancelPacket` and leaves
  the queue without a confirmation.
- The payload layouts come from Mojang's protocol 2225 schemas.

## Validation

- `MatchmakingPacketsTest` covers every state's toast text, and that the in-queue state shows no toast.
- `MatchmakingQueueTest` covers the whole-second clock, its restart on a repeated in-queue state, and the MM:SS padding.
- `HudToastUiTest` resolves the bundled 1.26.60.5 popup: title, time, F4 hint, hidden touch panels and both slides.

## Remaining limits

No server sends matchmaking states to the lab, so the popup has no paired native capture. The native keyboard route
from F4 to the exit action is not traced; the frontend follows the authored F4 hint.
