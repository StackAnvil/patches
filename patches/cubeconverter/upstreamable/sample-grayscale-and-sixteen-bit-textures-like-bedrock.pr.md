<!-- full-pr-body -->
A gray sample of 42 becomes opaque gray 113 through Java's default PNG color conversion. Bedrock samples it as 42 in all four channels. Grayscale textures could appear too bright or cover parts of a model that should show through.

Use `PackImage.texture()` for Bedrock rendering. It keeps explicit opacity, handles PNG transparency keys and reads the high byte of 16-bit samples. `image()` and PNG pass-through remain available for the source data. Classic rendering uses the sampled color image. Full material validation still checks the [documented channel counts](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/texturesetsreference/texturesetsconcepts/texturesetsintroduction?view=minecraft-bedrock-stable) before conversion.

I checked the 1.26.70.3 image reader with REA and compared the isolated build with in-game fixtures. All 576 particle samples matched the visible color or transparency, including grayscale JPEG, PNG and TGA controls. All 192 classic texture-set cases matched the expected visibility and the corresponding RGB or RGBA controls. The Gradle checks, API comparison and standalone PR build passed.

Created with GPT-6.3-Astra in Codex.
