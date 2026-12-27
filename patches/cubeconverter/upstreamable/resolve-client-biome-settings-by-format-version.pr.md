<!-- full-pr-body -->
Reading a valid older biome threw when its ambient addition was a sound name. A malformed newer override could also hide a working lower layer.

The [1.21.120 change](https://www.minecraft.net/en-us/article/minecraft--bedrock-edition-1-21-120) gives old additions a 0.0111 chance and copies ambient sounds underwater. I confirmed the float value in the 1.26.70.3 client. New files can set different underwater sounds. Biome queries now follow the [versioned component schemas](https://github.com/Mojang/bedrock-samples/tree/v1.26.70.3/metadata/json_schemas/client/biome).

The existing two-argument constructor still works. Java record patterns for `ClientBiome` need a third component for the format version.

All three regressions failed before the change and passed on both JSON builds afterward. The API check passed. I loaded 612 biome files from seven Mojang sample releases, including 1.21.110, 1.21.120 and 1.26.70.3. I also ran a muted Bedrock 1.26.70.3 client with a sky-color override in the same file. The override appeared with a string addition at 1.21.110, disappeared when I changed only the version to 1.21.120 and returned with the new asset and chance object. This checks file acceptance. I didn't listen to the ambient audio.

Created with GPT-6.3-Astra in Codex.
