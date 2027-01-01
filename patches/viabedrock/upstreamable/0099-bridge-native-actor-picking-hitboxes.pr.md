## Actor bounds and target selection

Keep native picking boxes, Java interaction proxies and negotiated client snapshots above the shared metadata state. Preserve alias click coordinates, connection lifetimes and ordinary Java interaction fallback.

## Design constraints

Send negotiated actor bounds and atomic picks with exact actor lifetime and hit context. Keep ordinary Java attacks when the capability is unavailable. Preserve block occlusion and server authority. V2 separates physical reach from the padded hit surface and advertises attack support in empty worlds.

## Validation and remaining limits

Regression coverage includes `NativeActorAttackTest`, `NativeActorHitboxesTest`, `NativeActorPickingMessageTest`, `InteractionHitboxProxiesTest`, and `ClientPlayerInteractionRangeTest`.

Native 26.60 controls cover selected boat hull, replacement, occlusion, ray, and reach cases.
Current-pin direct and proxy runs match seven armor-stand attack controls, including the return to Survival.
Both routes match eight block controls across stone, fence, diagonal approach, Survival, and Creative.
Ten fresh reticle samples precede each accepted Java input. Server checks also verify block placement or unchanged air.
Survival placement transactions travel inside `PlayerAuthInput`; the journal comparison includes those transactions.
Eye precision, other actor shapes, and overlapping multipart targets remain open.
Successful native attacks emit two `Animate` packets, while these Java controls emit one. Animation packet counts and timing remain open.

The [remote-player spawn control](0106-align-retained-remote-spawn-origins.pr.md) covers initial physical proxies and their first stationary movement update.

The [owning patch](0099-bridge-native-actor-picking-hitboxes.patch) retains implementation rationale and versioned evidence.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/upstreamable/0099-bridge-native-actor-picking-hitboxes.patch#L6-L83)

## Suggested verification

Place two actors along one ray and move the nearer one away. Check the selected identity and reported attack target.

## Local regression coverage

`BedrockActorPickingStateTest`, `NativeActorColorPayloadTest`
