## Purpose

With a Bedrock target, ViaFabricPlus compares the target version for every `Mth.sin` and `Mth.cos` call and every drawn glyph. The Bedrock version is a ViaVersion `SpecialProtocolVersion`, so each comparison allocates a comparator and repeats virtual calls. This PR adds two mixins that remove that cost in the add-on: a special version keeps the first comparator it returns, and `compareTo` returns 0 for the same instance before any comparator runs.

## Evidence

JFR render-thread samples on a Ryzen 7 5825U in a CubeCraft Bedrock lobby (6 to 10 players, about 100 entities): `ProtocolVersion.compareTo` and the `SpecialProtocolVersion` comparator took 1.6% to 2.6% of samples.

## Design

- The comparator only reads final fields, so a racing first call on another thread stores an equivalent comparator.
- Both injections use `require = 0`, so a changed ViaVersion only loses the speedup instead of failing to start.

## Validation

- The mixins compile and apply in a full client build, and the client starts with both injections active.
- The live frame-time effect has not been measured yet: the test server stopped accepting connections from the test machine before the profiling run.
