<!-- full-pr-body -->
ViaBedrock currently exports every combination of entity geometry and texture, even when a render controller selects only a few pairs. [CubeConverter 2.1.2](https://github.com/AlexProgrammerDE/CubeConverter/releases/tag/2.1.2) can identify those pairs and keep all combinations when it cannot predict the selection.

This also replaces the local Mocha wrapper with CubeConverter’s Java 17 MoLang runtime. Each actor keeps its own variables and compiled expressions. Pre-animation runs before controller selection, and nested render arrays resolve through CubeConverter. ViaBedrock supplies the query values. The MoLang module has no runtime dependencies.

[Mojang’s player definition](https://github.com/Mojang/bedrock-samples/blob/v1.26.70.3/resource_pack/entity/player.entity.json#L47-L96) splits a spear condition across 50 array entries. Evaluating each entry separately could run the body even when the condition was false. Initialization and pre-animation now keep those blocks together. An unset variable in an earlier entry no longer prevents a later independent entry from selecting the model. A syntax error elsewhere in the script no longer causes assignments in an inactive parenthesized branch to run.

A local ViaBedrock regression test read an unset variable before the condition, switched the condition between updates, and verified that a nested texture array selected the right skin both times. The upstream build and Checkstyle passed with the published 2.1.2 JitPack artifacts.

Earlier testing used the full StackAnvil stack on CubeCraft and Galaxite. Both reached gameplay and rendered custom actors. The Java client logged out-of-bounds texture coordinates while baking some item models on both servers. These runs include downstream patches.

Created with GPT-6.3 Astra in Codex.
