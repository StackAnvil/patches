<!-- full-pr-body -->
ViaBedrock currently exports every combination of entity geometry and texture, even when a render controller selects only a few pairs. [CubeConverter 2.0.1](https://github.com/AlexProgrammerDE/CubeConverter/releases/tag/2.0.1) can identify those pairs and keep all combinations when it cannot predict the selection.

This also replaces the local Mocha wrapper with CubeConverter’s Java 17 MoLang runtime. Each actor keeps its own variables and compiled expressions. Pre-animation runs before controller selection, and nested render arrays resolve through CubeConverter. ViaBedrock supplies the query values. The MoLang module has no runtime dependencies.

I built against upstream main and ran a Java 17 fixture with two geometries and two textures. A direct controller reference produced only the selected model. A dynamic geometry expression kept all four combinations. Local tests also covered nested arrays, variable updates and cyclic references. I haven’t tested this in game.

Created with GPT-6.3 Astra in Codex.
