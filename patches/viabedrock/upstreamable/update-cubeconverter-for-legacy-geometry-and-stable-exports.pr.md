<!-- full-pr-body -->
ViaBedrock currently exports every combination of entity geometry and texture, even when a render controller selects only a few pairs. [CubeConverter 2.1.0](https://github.com/AlexProgrammerDE/CubeConverter/releases/tag/2.1.0) can identify those pairs and keep all combinations when it cannot predict the selection.

This also replaces the local Mocha wrapper with CubeConverter’s Java 17 MoLang runtime. Each actor keeps its own variables and compiled expressions. Pre-animation runs before controller selection, and nested render arrays resolve through CubeConverter. ViaBedrock supplies the query values. The MoLang module has no runtime dependencies.

The upstream build and Checkstyle passed with the published JitPack artifacts. I tested the full StackAnvil stack on CubeCraft and Galaxite. Both reached gameplay and rendered custom actors. The Java client logged out-of-bounds texture coordinates while baking some item models on both servers. These runs include downstream patches.

Created with GPT-6.3 Astra in Codex.
