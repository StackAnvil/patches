<!-- full-pr-body -->
Particles could disappear after a bad UV pair or sample the wrong part of the texture after a custom direction omitted its vector. The result depends on the effect format.

`ParticleDefinition.parsedComponents().billboard()` now uses the effect version. The one-argument `ParticleComponents` constructor still works. Code using a record pattern needs to include the new `formatVersion` component.

I checked the [billboard reference](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/particlesreference/examples/particlecomponents/particle_appearance_billboard?view=minecraft-bedrock-stable) and traced the legacy and typed readers with REA in Bedrock 1.26.70.3. The older reader warns about `texturewidth` and `textureheight`. The client reads `texture_width` and `texture_height` and recognizes the direction mode `custom`.

I compared 1,152 in-game markers across four effect versions. The predicted texture colors matched 868 visible markers. All 284 cases that failed typed decoding were hidden in game. The check sampled the center of each billboard and used a fixed age for the flipbook controls. It does not measure frame timing.

All 227 installed effects loaded, including 214 compiled ones. The full Gradle checks, API comparison, both JSON distributions and 34 browser tests passed. I repeated the build, browser tests and marker comparison on this PR alone.

Created with GPT-6.3-Astra in Codex.
