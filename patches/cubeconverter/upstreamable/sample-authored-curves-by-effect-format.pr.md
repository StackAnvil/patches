<!-- full-pr-body -->
The same particle definition can produce different values in two effect formats. For example, a three-key Bézier chain with values 0, 4 and 8 returns 8 at the middle key in 1.20.79. It returns 4 in 1.20.80. Reading the curves without the effect version lost that distinction.

Use `ParticleDefinition.parsedCurves()` to bind an effect. It preserves the script version and applies the correct rules for node fields, endpoint sampling and missing assignments. The standalone decoder still accepts short aliases from hosts. Malformed legacy keys and node lists leave other curves available.

I checked the [particle curve documentation](https://mojang.github.io/bedrock-samples/Particles.html) and traced the two readers and four samplers in Bedrock 1.26.70.3 with REA. I used the curve outputs to select particle colors in game, then evaluated the same definitions in CubeConverter. All 2,372 comparable markers matched. I excluded 204 hidden markers, eight contradictory controls with unbound variables and eight two-point Béziers. The decoder still requires four controls for a Bézier.

I checked missing and misshapen nodes in game. Invalid time spellings and non-finite times have Java regressions only. I loaded all 227 installed effects, including 214 compiled ones. The full Gradle checks, API comparison, both JSON distributions and 34 browser tests passed. The equipment screenshot test timed out on the first run and passed on a full rerun. I repeated the build, browser tests and marker comparison on this PR alone.

Created with GPT-6.3-Astra in Codex.
