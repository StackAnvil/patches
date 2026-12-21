<!-- full-pr-body -->
An actor or attachable with one string in `scripts.initialize` used to fail during parsing. Keep that string intact as a single entry and preserve the existing handling for arrays.

The [actor resource reference](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/actor_resource_definition.v1.26.0?view=minecraft-bedrock-stable) specifies an array. REA inspection of Bedrock 1.26.70.3 confirmed the field lookup. Scalar input is a compatibility extension, and native acceptance is unverified.

The regression test reads the same initializer through both actor and attachable parsing.

The regression cases fail on master. This PR passes all 72 tests on each Gson variant in isolation. A three-minute CubeCraft replay in the Java client with all five changes passed pack loading and rendering checks. The replay checks integration. The regression tests exercise the specific edge cases.

Created with GPT-6.3 Astra in Codex.
