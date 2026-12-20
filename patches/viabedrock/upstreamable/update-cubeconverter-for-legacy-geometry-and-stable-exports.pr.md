<!-- full-pr-body -->
CubeConverter 1.3.2 lets a body’s bind pose rotate its child bones, which makes the legs of legacy llama models stick out sideways. [CubeConverter #11](https://github.com/oryxel1/CubeConverter/pull/11) keeps the rotation on the body’s own cubes.

This bump also [reduces UV allocations](https://github.com/oryxel1/CubeConverter/pull/12) and stabilizes [cube names](https://github.com/oryxel1/CubeConverter/pull/13), [face and texture order](https://github.com/oryxel1/CubeConverter/pull/14), and [cube insertion order](https://github.com/oryxel1/CubeConverter/pull/15) during export.

The latest tag predates these fixes, so this pins [d97a8a9b30](https://github.com/oryxel1/CubeConverter/commit/d97a8a9b30eef65809ac329f3a1dc6b1a2646787) through JitPack. The `vv-json` module and `transitive = false` stay unchanged.

## Verification

JitPack resolved the pin to the full merge commit. The standalone ViaBedrock build passed with the published module.

PR prepared with GPT-6.3 Astra in Codex.
