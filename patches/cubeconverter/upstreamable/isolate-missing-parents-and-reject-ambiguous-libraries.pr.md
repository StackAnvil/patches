<!-- full-pr-body -->
A missing parent used to prevent independent models in the same file from loading. Skip the dependent chain when another model can load. Keep an error when nothing resolves, and reject ambiguous external parents instead of silently choosing one.

The [legacy geometry reference](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.8.0?view=minecraft-bedrock-stable) describes the source format. Recovery and ambiguity handling are library decisions.

Regression tests cover a broken chain next to a valid one and duplicate identifiers in both modern and legacy libraries.

The regression cases fail on master. This PR passes all 73 tests on each Gson variant in isolation. A three-minute CubeCraft replay in the Java client with all five changes passed pack loading and rendering checks. The replay checks integration. The regression tests exercise the specific edge cases.

Created with GPT-6.3 Astra in Codex.
