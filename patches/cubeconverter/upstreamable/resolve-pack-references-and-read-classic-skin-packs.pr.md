The host supplies file access, MoLang evaluation, rendering and skin permissions. The readers keep original skin indices, report malformed language entries and resolve cape filenames. Sound samples follow Bedrock member order and inherit the preceding positional override.

The geometry and render array resolvers now walk long reference chains without recursion. Both reject cycles. Render arrays retain the existing safeguard against exponential expansion.

## Verification

I ran `./gradlew :test :vv-json:test` with `BEDROCK_SAMPLES` set to [Mojang's sample packs](https://github.com/Mojang/bedrock-samples) at v1.21.80.3 and v1.26.70.3. The tests resolve the vanilla creeper model and controller, plains fog, sound samples and English translations. A small item fixture references the vanilla apple texture.

I also built the TeaVM demo and ran its browser suite.
