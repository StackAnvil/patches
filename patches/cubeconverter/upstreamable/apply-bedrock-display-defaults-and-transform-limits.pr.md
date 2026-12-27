<!-- full-pr-body -->
CubeConverter filled missing display fields with identity transforms. A block with just `gui.fit_to_frame` could change shape in the hotbar after a round trip. Named contexts now start from their own presets. An out-of-range component restores only that vector. A detached lookup also resolves the older fixed-to-shelf fallback and ignores embedded values before 1.21.110. Saving an older file keeps the authored embedded values inactive unless another field requires a newer format. An unversioned model with an embedded display gets at least 1.21.110.

I compared the [display guide](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/blockreference/examples/itemdisplaytransforms?view=minecraft-bedrock-stable) and [shelf version change](https://learn.microsoft.com/en-us/minecraft/creator/documents/update1.26.40?view=minecraft-bedrock-stable) with Bedrock 1.26.70.3. REA shows GUI rotation `[30,45,0]` and third-person rotation `[70,45,0]`. I checked those values with an asymmetric block in the native client.

I exported 36 models before and after the change and loaded the outputs back into the game. In a single client session, the restored models matched the original color masks in all 18 hotbar slots and all nine armor-stand poses. First-person samples varied with the moving hand. The regression tests cover both JSON backends, version upgrades, mutable displays and vector bounds. The Gradle suite, API compatibility check and browser tests passed.

Created with GPT-6.3-Astra in Codex.
