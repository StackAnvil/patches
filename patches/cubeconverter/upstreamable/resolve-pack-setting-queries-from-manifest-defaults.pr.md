<!-- full-pr-body -->
Packs could declare sliders, toggles, dropdowns and multiselects, but actors in the viewer always saw zero. `PackResources.settings()` now exposes the authored defaults. The viewer binds all three [pack setting queries](https://learn.microsoft.com/en-us/minecraft/creator/documents/addons/custompacksettings?view=minecraft-bedrock-stable) before initialization, in dependency order. A host can still supply its own player-specific choices.

The Bedrock 1.26.70.3 client matched the browser on 188 readable markers across version 2 and 3 manifests, two script versions and stacked packs. REA confirmed that each query checks the setting type and that multiselect uses membership. The comparison excludes two obscured markers and two actors rejected by Bedrock for empty argument lists.

The new two-pack regression first returned 0 instead of 3. Both Gson test suites, the API comparison, the standalone build and all 30 standalone viewer tests passed.

Created with GPT-6.3-Astra in Codex.
