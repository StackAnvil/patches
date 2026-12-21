<!-- full-pr-body -->
A keyframe can jump at its exact timestamp. Retain both sides of the jump, sorted numeric times, ordered rotation steps and entity-relative rotation.

Layer 2 of 5. Base is feat/animation-timing.

Built this layer on Java 17 and ran the regression suites with standard and ViaVersion Gson. The combined parser accepted 1,283 clips and 167 controllers from Bedrock 1.26.70.3 base assets and CubeCraft packs. The StackAnvil adapter passed 248 focused tests with 33 environment-dependent tests skipped.

Created with GPT-6.3 Astra in Codex.
