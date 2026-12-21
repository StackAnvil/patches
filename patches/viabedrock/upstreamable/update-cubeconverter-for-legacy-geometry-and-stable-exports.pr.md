<!-- full-pr-body -->
CubeConverter 1.3.2 lets a body’s bind pose rotate its child bones, which makes the legs of legacy llama models stick out sideways. [CubeConverter #11](https://github.com/AlexProgrammerDE/CubeConverter/pull/11) keeps the rotation on the body’s own cubes.

This bump also [reduces UV allocations](https://github.com/AlexProgrammerDE/CubeConverter/pull/12) and stabilizes [cube names](https://github.com/AlexProgrammerDE/CubeConverter/pull/13), [face and texture order](https://github.com/AlexProgrammerDE/CubeConverter/pull/14), and [cube insertion order](https://github.com/AlexProgrammerDE/CubeConverter/pull/15) during export.

The new version also honors omitted cube pivots and bone defaults, inflates both faces of each cube and preserves rotations during multi-item export.

Pin [CubeConverter 0ec6ee1038](https://github.com/AlexProgrammerDE/CubeConverter/commit/0ec6ee1038c5308afe98975ac5ed7cfd770c9d74) for inherited bone rotations in single-item exports. CubeCraft's lobby banners need the quarter turn on their parent bones. Keep transitive dependencies off for `vv-json` and declare JOML explicitly for the rotation math.

## Verification

The local StackAnvil build uses the pinned source. A Java-feel replay of CubeCraft showed the floating game signs with the matching alias fix. The previous pin left the signs edge-on.

PR prepared with GPT-6.3 Astra in Codex.
