<!-- full-pr-body -->
[CubeConverter 1.4.1](https://github.com/AlexProgrammerDE/CubeConverter/releases/tag/1.4.1) fixes inherited bone rotations, mirrored UVs and missing texture mesh exports. Use the tagged `vv-json` module under the new repository owner.

Keep transitive dependencies enabled so CubeConverter supplies JOML 1.10.9. ViaBedrock keeps its existing compile-only dependency on ViaVersion Common.

The upstream Java 25 build and Checkstyle passed with the published JitPack artifact. Gradle resolved JOML on both classpaths and ViaVersion Common 5.13.2 only on the compile classpath. A separate export check preserved a 45° bone rotation.

Created with GPT-6.3 Astra in Codex.
