<!-- full-pr-body -->
The [Bedrock geometry reference](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.26.40?view=minecraft-bedrock-stable) lists string entries as well as mesh objects for `texture_meshes`. Reading a name as an object used to throw. Give named meshes identity transforms and keep the order of mixed entries.

REA inspection of Bedrock 1.26.70.3 confirmed the field lookup. The documented schema supplies the evidence for the string form. This change reads metadata and does not add a voxel renderer.

The regression test recompiles and reads the mixed list, checking transforms and pixel depth.

The regression cases fail on master. This PR passes all 72 tests on each Gson variant in isolation. A three-minute CubeCraft replay in the Java client with all five changes passed pack loading and rendering checks. The replay checks integration. The regression tests exercise the specific edge cases.

Created with GPT-6.3 Astra in Codex.
