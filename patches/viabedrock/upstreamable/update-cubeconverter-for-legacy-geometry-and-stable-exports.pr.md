<!-- full-pr-body -->
ViaBedrock currently exports every combination of entity geometry and texture, even when a render controller selects only a few pairs. [CubeConverter 2.1.0](https://github.com/AlexProgrammerDE/CubeConverter/releases/tag/2.1.0) can identify those pairs and keep all combinations when it cannot predict the selection.

This also replaces the local Mocha wrapper with CubeConverter’s Java 17 MoLang runtime. Each actor keeps its own variables and compiled expressions. Pre-animation runs before controller selection, and nested render arrays resolve through CubeConverter. ViaBedrock supplies the query values. The MoLang module has no runtime dependencies.

The MoLang dependency pins [CubeConverter’s multiline script fix](https://github.com/AlexProgrammerDE/CubeConverter/commit/6b211c162d0dfc36a35d99260571352a45cb8542). [Mojang’s player definition](https://github.com/Mojang/bedrock-samples/blob/v1.26.70.3/resource_pack/entity/player.entity.json#L47-L96) splits a spear condition across 50 array entries. Evaluating each entry separately could run the body even when the condition was false. Initialization and pre-animation now keep those blocks together.

A local ViaBedrock regression test switched the condition between updates and verified that a nested texture array selected the right skin both times. The upstream build and Checkstyle passed with the pinned JitPack artifact.

Earlier testing used the full StackAnvil stack on CubeCraft and Galaxite. Both reached gameplay and rendered custom actors. The Java client logged out-of-bounds texture coordinates while baking some item models on both servers. These runs include downstream patches.

Created with GPT-6.3 Astra in Codex.
