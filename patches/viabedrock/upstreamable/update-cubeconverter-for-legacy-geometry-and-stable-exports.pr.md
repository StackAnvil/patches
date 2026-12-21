<!-- full-pr-body -->
CubeConverter 1.3.2 lets a body’s bind pose rotate its child bones, which makes the legs of legacy llama models stick out sideways. [CubeConverter #11](https://github.com/AlexProgrammerDE/CubeConverter/pull/11) keeps the rotation on the body’s own cubes.

This bump also [reduces UV allocations](https://github.com/AlexProgrammerDE/CubeConverter/pull/12) and stabilizes [cube names](https://github.com/AlexProgrammerDE/CubeConverter/pull/13), [face and texture order](https://github.com/AlexProgrammerDE/CubeConverter/pull/14), and [cube insertion order](https://github.com/AlexProgrammerDE/CubeConverter/pull/15) during export.

The new version also honors omitted cube pivots and bone defaults, inflates both faces of each cube and preserves rotations during multi-item export.

Use the new owner’s JitPack group and pin [6a6782d7d3](https://github.com/AlexProgrammerDE/CubeConverter/commit/6a6782d7d3649c860ea5446ea9660ee576d6edaa). The `vv-json` module and `transitive = false` stay unchanged.

## Verification

JitPack resolved the pin to the full merge commit. The standalone ViaBedrock build passed with the published module.

PR prepared with GPT-6.3 Astra in Codex.
