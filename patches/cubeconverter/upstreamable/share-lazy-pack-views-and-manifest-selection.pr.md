<!-- full-pr-body -->
A client needs the selected subpack for rendering and the complete pack for caching and export. Keeping those views in sync currently requires each consumer to implement its own file overlay.

`BedrockResourcePack.open` finds the pack root and reads the manifest through a caller-supplied decoder. Selecting a declared folder exposes its overrides and falls back to base files. The host decides how to handle an unknown selection.

`PackFiles` and `PackView` work without Gson. They list paths without reading assets and record replacements at their physical paths. Exporting the source retains unselected variants. Values are shared by reference, so callers should replace mutable values through `put`.

The clean Gradle build passed, including tests for lazy reads, wrapped roots, path validation and isolated writes. StackAnvil’s ViaBedrock resource tests and Checkstyle also passed. A generated client `.mcpack` fixture verified that editing and exporting one variant preserves the others. ViaBedrock handles ZIP extraction and decryption.

Created with GPT-6.3 Astra in Codex.
