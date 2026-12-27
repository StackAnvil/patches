<!-- full-pr-body -->
A pack could load in Bedrock but lose its animation or draw in CubeConverter when an identifier changed case. Controller transitions could also fail validation even when the target state existed.

This change covers actor resource dictionaries, clip and controller indexes, geometry references, state transitions and viewer playback. It keeps file paths case-sensitive. Hosts retain the selected source and format version for versioned MoLang evaluation.

I compared the Windows Bedrock 1.26.70.3 client with the viewer on 1,054 readable markers for aliases, references, competing names and pack overrides. Two markers were hidden and excluded. The pack reader matched another 192 geometry selections across four format versions. Native reader inspection confirmed separate name handling for geometry aliases, animation controllers, state entries and transition targets.

The isolated PR passed the distribution tests and 34 Playwright tests. The full stack also passed API compatibility checks, both Java distributions and 34 browser tests. I loaded all 222 actors from the installed resource layers and all 188 actors in the matching Mojang sample set.

Created with GPT-6.3-Astra in Codex.
