## Purpose

With a Bedrock target, ViaFabricPlus compares the target version for every `Mth.sin` and `Mth.cos` call and every drawn glyph. The Bedrock version is a ViaVersion `SpecialProtocolVersion`, so each comparison allocates a comparator and repeats virtual calls. This PR adds two optional mixins that remove that cost until ViaVersion ships the same change.

## Evidence

JFR render-thread samples on a Ryzen 7 5825U in a CubeCraft Bedrock lobby (6 to 10 players, about 100 entities): `ProtocolVersion.compareTo` and the `SpecialProtocolVersion` comparator took 1.6% to 2.6% of samples.

## Related

- ViaVersion/ViaVersion#5168 makes the same change in ViaVersion itself and is the proper fix. Remove these mixins once it ships.
- ViaVersion/ViaFabricPlus#1408 caches the target version checks at the two ViaFabricPlus call sites. It saves the remaining lookup on top of either fix.

## Validation

- The mixins compile and apply in a full client build, and the client starts with both injections active.
- Both injections use `require = 0`, so a changed ViaVersion only loses the speedup.
- The live frame-time effect has not been measured yet: the test server stopped accepting connections from the test machine before the profiling run.
