Forward local game-mode updates even before the local actor has a player-list entry, using its StartGame unique ID. Keep the local profile and game-mode event updates on their existing path.

Retain remote game types from spawn and player updates so world-default changes refresh inherited modes, including stale spectator state outside render distance. Preserve those modes across list refreshes, clear them on removal or actor replacement, and include the effective mode when re-adding a profile. Only send remote updates when the effective Java mode changes.

| Before | After |
| --- | --- |
| ![The profile update omits all three game modes](https://github.com/user-attachments/assets/d1bca6f0-8f65-485c-a7e9-9e62672535a9) | ![The profile update carries Creative, Spectator and Survival](https://github.com/user-attachments/assets/0a864095-77cf-447a-8870-1b21c26961c9) |

The packet fixture refreshes the player list with a Survival world default. The Java profile now receives the local actor’s mode on every refresh.

<details>
<summary>Earlier tests and build checks</summary>

Current tests target Bedrock 1.26.60, protocol 2225.
[Mojang's packet description](https://mojang.github.io/bedrock-protocol-docs/1.26.51/packets/update-player-game-type-packet/) identifies the update as a cache refresh for all clients.
The [default-mode packet](https://mojang.github.io/bedrock-protocol-docs/1.26.51/packets/set-default-game-type-packet/) changes the shared default.
These references support packet purpose, without supplying new enum values.

Packet tests cover remote updates, inherited defaults, local events, cache identity changes, and repeated local profile refreshes in Creative, Spectator, and Survival. The refresh regression fails with the previous handler because it writes Survival for the local Creative profile. Remote Adventure state remains unchanged.

A controlled protocol-2225 replay preserves captured official Bedrock 1.26.60.5 skin and profile payloads, then adds declared mode transitions and a repeated captured list packet. Read-only installed-client observations compare the player entity, current profile, and movement controller. The add-on's [player profile refresh](https://github.com/StackAnvil/patches/blob/main/patches/viafabricplus-bedrock/upstreamable/0002-native-entities-and-skins.pr.md) handles Java's separate stale-profile cache.

The complete core build and both Checkstyle tasks pass. Direct and proxy replays check the selected mode/profile transitions and complete transport. These controls do not establish complete movement, aim, graphics, or remote skin parity.

Validation on the standalone production diff over `da6391a7b8714673331cee1d54b8dc9aae0460e5`:

- `bun run pr check viabedrock --patch 0007-forward-local-game-mode-updates.patch` passed.
- `bun run pr build viabedrock --patch 0007-forward-local-game-mode-updates.patch` passed with the installed Java 25 runtime and unchanged upstream Java 17 toolchain baseline.
- `./gradlew --no-daemon --max-workers=2 --console=plain checkstyleMain checkstyleTool` passed with the Java 25 build environment.
- `assertPrProductionChanges` and `git diff --check` passed; exactly one commit changes four production Java files.

Local regression tests remain in the saved StackAnvil patch and are excluded from this PR, along with test dependencies and test-only configuration. They were not rerun in this standalone checkout. No fresh native gameplay comparison was performed.

</details>
