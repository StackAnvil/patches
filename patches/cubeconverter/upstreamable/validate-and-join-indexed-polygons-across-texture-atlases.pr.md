<!-- full-pr-body -->
Joining meshes with different atlases can corrupt UVs or duplicate shared normals. Validate dimensions, index ranges and budgets before expanding faces, then offset each buffer independently. Tests cover two atlas sizes, shared normals, invalid indices and limits.

Layer 2 of 5 in the unreleased 1.5 geometry stack. Base is feat/1.5-core. Merge in order.

The Gradle build passed at this layer with Java 17. I also tested the combined stack in StackAnvil with 848 CubeCraft models, 11 vanilla sprite models and live bow release and crossbow loading on a Bedrock server. The CubeCraft sample contained no polygon or texture meshes. Indexed polygon composition is covered by regression tests.

Created with GPT-6.3 Astra in Codex.
