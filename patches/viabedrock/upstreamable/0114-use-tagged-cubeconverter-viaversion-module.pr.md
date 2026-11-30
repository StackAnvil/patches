ViaBedrock currently pins CubeConverter 1.3.1. Move to 1.3.2, which merges the bind pose rotation and negative-size cube fitting fixes.

Use `com.github.oryxel1.CubeConverter:vv-json:1.3.2` instead of `1.3.1`.
The named module preserves the ViaVersion Gson API and avoids the repository aggregate, which can include both Gson variants.
Keep `transitive = false` so ViaBedrock retains its dependency choices. No Java source changes are required.

[CubeConverter 1.3.2](https://github.com/oryxel1/CubeConverter/tree/1.3.2) includes:

- [PR #9](https://github.com/oryxel1/CubeConverter/pull/9): older geometry keeps a bone's rest orientation from `bind_pose_rotation` when it has no `rotation`. The vanilla villager and zombie villager brims lie flat again.
- [PR #10](https://github.com/oryxel1/CubeConverter/pull/10): item model fitting measures both corners of every cube. Inside-out overlay layers with a negative size no longer push a model past Java's element bounds.

Validation:

- CubeConverter's tagged commit builds both Gson variants and runs their regression tests on Java 17.
- [JitPack published the tagged `vv-json` module](https://jitpack.io/com/github/oryxel1/CubeConverter/1.3.2/build.log).
- The standalone PR applies to the pinned ViaBedrock base without StackAnvil setup.
