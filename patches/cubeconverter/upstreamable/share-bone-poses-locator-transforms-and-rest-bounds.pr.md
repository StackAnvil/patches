<!-- full-pr-body -->
Renderers need reusable bone and locator operations without a Minecraft dependency. Share Java export poses, local transforms, pivot-relative attachments and unrotated cube bounds. Tests cover cycles, inherited rotation, scale suppression, entity-relative translation and inflation.

Layer 5 of 5 in the unreleased 1.5 geometry stack. Base is feat/1.5-sprites. Merge in order.

The Gradle build passed at this layer with Java 17. I also tested the combined stack in StackAnvil with 848 CubeCraft models, 11 vanilla sprite models and live bow release and crossbow loading on a Bedrock server. The CubeCraft sample contained no polygon or texture meshes. Indexed polygon composition is covered by regression tests.

Created with GPT-6.3 Astra in Codex.
