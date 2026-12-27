<!-- full-pr-body -->
Texture sets could change color or load the wrong file. Eight-digit hex values put alpha first, and image names are relative to the definition even when they start with `textures/`. The material reader now checks the original image channels before a TGA expands to ARGB. Classic rendering still only needs the color layer.

Bedrock 1.26.70.3 accepted the 1.16.100 and 1.21.30 schemas. REA confirmed the extra subsurface layer in the second schema and the checks for mutually exclusive layers. The [texture set guide](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/texturesetsreference/texturesetsconcepts/texturesetsintroduction?view=minecraft-bedrock-stable) describes a uniform heightmap, but the client rejected numeric and hex heightmaps in both formats.

The isolated build, both JSON suites, image tests and API check passed. All 412 image selection and rejection checks matched in-game fixtures. I checked uniform colors separately and loaded all 3,170 texture sets from the installed pack stack. The client tests used classic rendering. They do not measure light or subsurface shading.

Created with GPT-6.3-Astra in Codex.
