<!-- full-pr-body -->
A skin pack with a French pack name and an English-only skin label showed the raw skin ID. A missing locale lost the pack name as well.

Read the English labels from the selected manifest directory first, then apply locale overrides. Both reads use the caller's metadata limit. The regression includes a misleading translation outside the nested pack.

REA confirmed that the 1.26.70.3 skin reader takes separate localization names for the pack and its entries. [Skin pack packaging](https://learn.microsoft.com/en-us/minecraft/creator/documents/packagingaskinpack) defines the keys. The [language file rules](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/mctoolsvalreference/langfiles?view=minecraft-bedrock-stable) specify the English fallback. I did not change the live client's language.

Both JSON backends returned `pilot` instead of `Captain` before the fix. Both pass now, along with the API comparison and standalone build.

Created with GPT-6.3-Astra in Codex.
