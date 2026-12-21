<!-- full-pr-body -->
CubeConverter 1.3.2 lets a body’s bind pose rotate its child bones, which makes the legs of legacy llama models stick out sideways. [CubeConverter #11](https://github.com/AlexProgrammerDE/CubeConverter/pull/11) keeps the rotation on the body’s own cubes.

This bump also [reduces UV allocations](https://github.com/AlexProgrammerDE/CubeConverter/pull/12) and stabilizes [cube names](https://github.com/AlexProgrammerDE/CubeConverter/pull/13), [face and texture order](https://github.com/AlexProgrammerDE/CubeConverter/pull/14), and [cube insertion order](https://github.com/AlexProgrammerDE/CubeConverter/pull/15) during export.

The new version also honors omitted cube pivots and bone defaults, inflates both faces of each cube and preserves rotations during multi-item export.

[CubeConverter 3fc4098b7f](https://github.com/AlexProgrammerDE/CubeConverter/commit/3fc4098b7fb75205ee8cafcbb63a49009db81780) also resolves geometry parents across files, preserves item bindings and actor effects, and swaps the side strips of mirrored boxes. Keep transitive dependencies off for `vv-json` and declare JOML explicitly for rotation math.

## Verification

The StackAnvil build uses the pinned source. I compared Java exports of CubeCraft models from both pins. The Lucky Block character now uses the striped outer texture on its right sleeve. ViaBedrock tests cover a child that inherits geometry from a different pack and a string item binding that needs no condition.

PR prepared with GPT-6.3 Astra in Codex.
