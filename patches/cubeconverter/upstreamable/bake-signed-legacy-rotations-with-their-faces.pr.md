<!-- full-pr-body -->
A mirrored face could end up on the wrong side of a model. Legacy export also cleared signed quarter turns before applying them. For example, a cube rotated by [90, 22.5, 0] exported like one rotated by [0, 22.5, 0].

Keep face materials, UVs and rotation together during Java export. Callers can bind material names through `getMaterialTextures()`. Preserve the source model for other renderers.

The [geometry schema](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.21.0?view=minecraft-bedrock-stable) defines mirror behavior and locators. The [mesh schema](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.8.0?view=minecraft-bedrock-stable) describes polygon and texture meshes. Expose both on their owning bone, including bones without cubes. Renderers can read the vertices and texture mesh parameters. Java cuboids cannot represent arbitrary triangles.

`BedrockGeometryModel.compile()` now writes the editable model as modern geometry. Preserve [item display transforms](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/blockreference/examples/itemdisplaytransforms?view=minecraft-bedrock-stable) and fold pivot offsets into Java translations for shared display contexts.

Both Gson builds passed regression tests. The combined build processed 848 CubeCraft models with 305 mirrored per-face cubes, 63 face materials and 31 locators. The carving knife exported its hand transform. REA confirmed geometry and display keys in Bedrock 1.26.70.3. Tests cover the transform math and legacy modes. The CubeCraft lobby replay checks loading and visible models, not every transform or mesh.

Created with GPT-6.3 Astra in Codex.
