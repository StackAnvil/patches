ViaBedrock can read manifest versions, block faces, biome fog bindings and sound mappings through the shared readers. Interactive sounds retain both the fallback and each surface override. The add-on can bind motion and emission expressions to its MoLang runtime.

The [collision schema](https://github.com/Mojang/bedrock-samples/blob/v1.26.70.3/metadata/json_schemas/client/particles/1.26.70/particle_motion_collision.json) sets the radius range from 0 to 0.5. I checked the Windows 1.26.70.3 client with REA. It clamps the radius, uses 2 as the minimum event speed and reads the full event array. Tests cover a single event and a list of 300 events.

### Verification

Both Gson distributions passed the upstream build and tests. I also ran the optional checks against [v1.21.80.3](https://github.com/Mojang/bedrock-samples/tree/v1.21.80.3) and [v1.26.70.3](https://github.com/Mojang/bedrock-samples/tree/v1.26.70.3). They check selected schema fields and references between vanilla files.

To repeat those checks, set `BEDROCK_SAMPLES` to the root of either sample checkout. Run `./gradlew :test --rerun :vv-json:test --rerun`.
