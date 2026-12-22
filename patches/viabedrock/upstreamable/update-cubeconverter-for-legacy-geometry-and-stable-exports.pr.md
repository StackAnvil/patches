<!-- full-pr-body -->
Use the same [CubeConverter revision](https://github.com/AlexProgrammerDE/CubeConverter/commit/723819e8e65accbb914deae008a0a7425005afa2) for `vv-json` and the MoLang modules. This revision includes fixes for inherited bone rotations, mirrored UVs and missing texture mesh exports.

Keep transitive dependencies enabled so CubeConverter supplies JOML 1.10.9. ViaBedrock keeps its existing compile-only dependency on ViaVersion Common.

Run the geometry export tests and check that the runtime classpath includes JOML and excludes ViaVersion Common.

Created with GPT-6.3 Astra in Codex.
