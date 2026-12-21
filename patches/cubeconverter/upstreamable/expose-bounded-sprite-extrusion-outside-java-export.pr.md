<!-- full-pr-body -->
The same sprite math was duplicated in a renderer. Expose bounded extrusion with caller-selected depth defaults and keep the Java cutout fallback. Tests cover alpha 1 and 2, string entries, UV centers, explicit depth and overflow.

Layer 4 of 5 in the unreleased 1.5 geometry stack. Base is feat/1.5-inheritance. Merge in order.

The Gradle build passed at this layer with Java 17. I also tested the combined stack in StackAnvil with 848 CubeCraft models, 11 vanilla sprite models and live bow release and crossbow loading on a Bedrock server. The CubeCraft sample contained no polygon or texture meshes. Indexed polygon composition is covered by regression tests.

Created with GPT-6.3 Astra in Codex.
