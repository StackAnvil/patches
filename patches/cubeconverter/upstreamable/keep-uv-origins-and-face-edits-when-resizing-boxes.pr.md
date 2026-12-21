<!-- full-pr-body -->
Changing the depth of a box from 3 to 5 moved its UV origin from `[1, 1]` to `[-1, -1]`. Save the source origin and lay out untouched faces against the resized box before Java conversion.

If a caller edits or removes a face, export the per-face form described in the [Bedrock geometry reference](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.26.40?view=minecraft-bedrock-stable). This keeps changes to coordinates, rotation and material bindings that a compact origin cannot express.

The two regression tests exercise resizing and face edits through actual model exports. I also increased the depth of every box by two units across 848 CubeCraft models in memory. All 3,198 origins shifted on master and all 3,198 stayed fixed with this change.

The regression cases fail on master. This PR passes all 73 tests on each Gson variant in isolation. A three-minute CubeCraft replay in the Java client with all five changes passed pack loading and rendering checks. The replay checks integration. The regression tests exercise the specific edge cases.

Created with GPT-6.3 Astra in Codex.
