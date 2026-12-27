<!-- full-pr-body -->
A following Catmull-Rom key could bend a linear segment, and duplicating an endpoint changed the first and last slopes. Use the starting key’s interpolation mode, the authored post vectors and a continuation of the edge slope. Supply a constant resolver so a spline can use folded math without running dynamic scripts.

Correct the fraction exposed to `query.key_frame_lerp_time` at a key, handle omitted sides and accept mixed-case rotation axes and interpolation names. Keep the existing frame constructor, sampler and standalone track reader. Playback rejects invalid timed scalars and short vectors at their source path.

I compared 168 samples in Bedrock 1.26.70.3 with the standalone browser build. A fixture read `query.bone_orientation_trs` on an animated bone and selected a texture for each comparison. All matched. REA confirmed how the client reads constants and fills missing neighbors.

The [animation guide](https://learn.microsoft.com/en-us/minecraft/creator/documents/animations/animationsoverview?view=minecraft-bedrock-stable) describes scalar shorthand. In separate malformed-clip fixtures, direct scalars worked, while short arrays and scalar timeline keys stopped the clip from playing. The library still lets callers inspect other definitions independently.

All 539 versioned vanilla clips loaded. Gradle checks, the API comparison, both Gson distributions, the standalone build and all 29 standalone browser tests passed.

Created with GPT-6.3-Astra in Codex.
