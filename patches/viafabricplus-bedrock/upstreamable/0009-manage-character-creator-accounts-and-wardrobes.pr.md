# feat(appearance): manage Character Creator accounts and wardrobes

## Purpose

Keep character slots, persona recipe assembly, owned catalogs, purchases and emote account selection above the shared native rendering runtime. Preserve signed appearance selection, classic skin changes and account-specific asset lifetimes.

## Design constraints

Keep account entitlement, downloaded assets, character recipes, previews, and in-world playback under distinct owners. Assemble persona geometry and tints without leaking mutable resources across characters.

World-player `target_y_rotation` applies the native float wrap and the -85/+85-degree limits. Unordered wrapped values select the lower bound. Server player controller selection uses the same helper. Existing GUI camera overrides retain their previous values.

World-player pitch samples the shortest angular delta before animation and controller evaluation. The interpolation owner supplies native previous pitch before Java normalizes its public field. The final sample remains unwrapped. Actors without a native snapshot retain Java sampling. GUI camera extraction takes precedence over the world sample.

Prerequisites:

- viafabricplus-bedrock/0008-share-native-actor-and-resource-runtime.patch: Land shared actor and resource playback before account appearance selection.

- viabedrock/0061-expose-native-player-emotes.patch: Publish negotiated emote actions, session identity routing and world chat policy before enabling direct and proxy wheel controls.

## Validation and remaining limits

Regression coverage includes `BedrockAccountAppearanceTest`, `BedrockAppearanceStoreTest`, `BedrockBuiltinAssetsTest`, `BedrockCharacterColorsTest`.

Current Bedrock 1.26.60.5/protocol 2225 registration identifies target-y callback `0x140684fd0` and helper `0x142c896e0`. The observed remote-player vtable resolves its head and body getters to the matching native components. Original instructions execute 60 controls. Actor type, interpolated virtual getters, and CRT remainder are explicit fixture boundaries. The original wrapper, angle arithmetic, limit, and result publication execute. The player query-map regression covers limits, tiny angles, signed zero, and non-finite input.

Original target-x callback `0x140684ec0` and head-x callback `0x142cb53a0` agree on 15 pitch controls. Head-x uses numeric index zero. Synthetic rotation storage and CRT remainder are explicit boundaries. The query-map regression covers both wrap directions, ordinary pitch, alpha one, and the Java fallback. Previous 179/current -179 yields 180 at half a tick and 181 at alpha one.

The live official client supplies twelve interpolation transitions and twelve rendered target-x results on matching peer packets. Original-code execution reproduces every native query result. At a normal wrap, native previous pitch remains near +179.67 degrees while Java shifts its public field near -180.33 degrees. Baseline comparisons find eleven direct and twelve ViaProxy samples whose query results differ by 360 degrees.

The rebuilt direct and ViaProxy clients retain the matching native history in all 66 and 69 sampled frames. Both original query callbacks reproduce every result bit for bit at each recorded Java frame alpha. The query-map regression covers native history despite a different public Java field. The handler regression fails before history retention and covers a following head-only packet and context retirement. These comparisons establish selected state transitions, not wall-clock timing. Broader histories, scheduler order, and complete frame parity remain unverified.

Fourteen-phase installed direct and ViaProxy controls use matching peer skin, spawn, and movement bytes against the native fixture. A private scheduling pause aligns the intermediate normal-then-teleport state and the first three body ticks after teleport. All four sampled angles match the twelve traced native phases. The [movement comparison](0041-interpolate-native-remote-player-movement.pr.md) describes the state controls and their limits.

Three settled images per phase compare six colored markers. Median centroids differ by at most 0.26% of a viewport axis, and boundaries differ by at most 0.42%. The previously mismatched teleport head centroid now differs by less than 0.10% of either axis. All marker visibility checks agree. Solid-color heads do not establish every face orientation. Complete pose, skin, and frame-timing parity remain unverified.

Controlled account and emote references cover specific operations. Purchases, missing receipt keys, unavailable emotes, profile/LOD behavior, armor masking, and native multiplayer timing remain open.

The [owning patch](0009-manage-character-creator-accounts-and-wardrobes.patch) retains implementation rationale and versioned evidence.

## Built-in straight mouth

Bedrock 1.26.60.5 ships the straight mouth, piece `52dd0726`, in its built-in persona pieces as `persona_mouth`.
It was missing from the type table, so account characters that equip it failed before their model loaded.

## Older piece pose chains

Older Marketplace pieces, such as beards, braids, prosthetic arms and wings, pose `body` under `hip`.
The 1.26.60.5 skeleton places `body` under `waist` and merges first, so it keeps its parent as it already keeps its pivots.

All 523 owned non-emote Character Creator items assemble and render in local test characters built from an account character.
Three combined outfits with these pieces render on the player after login to BDS 1.26.60.6.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viafabricplus-bedrock/upstreamable/0009-manage-character-creator-accounts-and-wardrobes.patch#L7-L247)
