<!-- full-pr-body -->
Renderers need geometry primitives without the parser and Java exporter. Compile them as a separate core module and include the same sources in both existing distributions. The clone test exercises attachment isolation in all three builds.

Layer 1 of 5 in the unreleased 1.5 geometry stack. Base is master. Merge in order.

The Gradle build passed at this layer with Java 17. I also tested the combined stack in StackAnvil with 848 CubeCraft models, 11 vanilla sprite models and live bow release and crossbow loading on a Bedrock server. The CubeCraft sample contained no polygon or texture meshes. Indexed polygon composition is covered by regression tests.

Created with GPT-6.3 Astra in Codex.
