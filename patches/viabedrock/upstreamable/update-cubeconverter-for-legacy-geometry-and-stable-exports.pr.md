<!-- full-pr-body -->
CubeConverter 1.3.2 lets a body’s bind pose rotate its child bones, which makes the legs of legacy llama models stick out sideways. [CubeConverter #11](https://github.com/AlexProgrammerDE/CubeConverter/pull/11) keeps the rotation on the body’s own cubes.

This bump also [reduces UV allocations](https://github.com/AlexProgrammerDE/CubeConverter/pull/12) and stabilizes [cube names](https://github.com/AlexProgrammerDE/CubeConverter/pull/13), [face and texture order](https://github.com/AlexProgrammerDE/CubeConverter/pull/14), and [cube insertion order](https://github.com/AlexProgrammerDE/CubeConverter/pull/15) during export.

The new version also honors omitted cube pivots and bone defaults, inflates both faces of each cube and preserves rotations during multi-item export.

Pin [CubeConverter ee44d7b2f9](https://github.com/AlexProgrammerDE/CubeConverter/commit/ee44d7b2f99025d7228ba4ced3edbf4eb4214ee6) for inherited bone rotations in single-item exports. CubeCraft's lobby banners need the quarter turn on their parent bones. Keep transitive dependencies off for `vv-json` and declare JOML explicitly for the rotation math.

[CubeConverter #28](https://github.com/AlexProgrammerDE/CubeConverter/pull/28) gives the renderer access to bone locators, polygon meshes and texture meshes. It also keeps the material on the correct face when a model mirrors a cube.

## Verification

The local StackAnvil build uses the pinned source. A Java-feel replay of CubeCraft showed the floating game signs with the matching alias fix. Earlier versions without inherited rotations left the signs edge-on.

PR prepared with GPT-6.3 Astra in Codex.
