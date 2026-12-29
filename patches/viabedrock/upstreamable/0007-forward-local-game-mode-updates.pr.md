<!-- full-pr-body -->
Keep the local player's game mode when Bedrock refreshes the player list. Previously, a refresh could show a Creative player as Survival in Java.

Track which remote players inherit the world default. When that default changes, update only the remote profiles whose effective mode changed. Apply player list changes in order. When one packet removes and re-adds a UUID, keep the loaded actor's mode or the replacement actor's spawn mode and accept later updates for that actor.

Bedrock 1.26.70.3 checks the player list and looks up the live player before applying `UpdatePlayerGameType`. Apply the same check to local and remote players. Ignore updates if the player is missing from the list, unloaded, or has a different UUID from the listed player.

Verified with a standalone ViaBedrock build and 19 StackAnvil packet and storage tests. The tests cover missing and mismatched players, mode inheritance, local game mode events, repeated profile refreshes, and actor replacement in one or two list packets. The packet ordering checks use fixtures and inspection of the official client. No new gameplay replay was run.
