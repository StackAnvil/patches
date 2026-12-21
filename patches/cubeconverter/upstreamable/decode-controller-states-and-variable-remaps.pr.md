<!-- full-pr-body -->
Controller transitions and variable declarations have an observable order. Preserve that order, validate targets and sample sorted remap curves without coupling the library to a player.

Layer 4 of 5. Base is feat/animation-sampling.

Built this layer on Java 17 and ran the regression suites with standard and ViaVersion Gson. The combined parser accepted 1,283 clips and 167 controllers from Bedrock 1.26.70.3 base assets and CubeCraft packs. The StackAnvil adapter passed 248 focused tests with 33 environment-dependent tests skipped.

Created with GPT-6.3 Astra in Codex.
