# Show native matchmaking queue state toasts

`ClientboundMatchmakingState` (protocol 2225, packet 353) now decodes its state, destination name and optional
triggering-player fields. Each state maps to the native `matchmaking.toast.*` text and is queued through the native toast
presenter, so Java and proxy players see the same queue messages as the native client.

## Native evidence

- Native state dispatch `0x146bb5280-0x146bb6ba7` switches on the state byte at `+0x30` and formats the
  `matchmaking.toast.*` keys. The queue and found states call `0x1421f7810` and `0x1421f7f40` with the destination name.
- The payload layout comes from Mojang's protocol 2225 `ClientboundMatchmakingStatePacketPayload` schema: state `uint8`,
  destination name string, optional `MatchmakingStateOptions` with the triggering player name and local-player flag.
- `matchmaking.toast.*` strings resolve from the bundled vanilla `texts/en_US.lang` layer.

## Validation

- `MatchmakingPacketsTest` covers every state, the local and named canceling-player branches, the
  `PlayerLeftServer` variants, the missing-options fallback, and the silent idle state.

## Remaining limits

The interactive queue popup is the native `matchmaking_popup` scene (`0x14f570f9d`), which the add-on has no scene host
for. The queue action `ServerboundMatchmakingCancel` (packet 356) is therefore not exposed; leaving the server still
cancels the queue on the server. No native pixel comparison was run.
