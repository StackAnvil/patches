## Review guide

- Start with `JsonDecoder`, `JsonCodec` and `JsonField`. A field can declare aliases, defaults and validation. Missing fields and explicit JSON nulls have separate behavior. Lenient fields report warnings when they use a fallback.
- `BedrockCodecs` handles identifiers, resource paths, colors, versions and numeric keys. Controller curves reject duplicate numeric keys such as `1` and `1.0`. Particle events preserve the original keys.
- `tryDecode` returns diagnostics with source paths. Only readers that opt into recovery, such as `BlockEntry.RECOVERING_DOCUMENT`, skip invalid entries. Inspect the diagnostics before using a partial result.
- `DecodeContext` carries a format version and diagnostic sink. Hosts still choose their animation limits. The library adds no global cap or dependency.

Recompile consumers of the earlier snapshot. The declared types of `STRING`, `INT` and `FLOAT` changed to expose their validation methods. The shared codec packages add 515 lines net and the remaining production code removes 162, for a net increase of 353 lines.

## Verification

- Ran the full Gradle suite with fixtures from Mojang's Bedrock samples v1.21.80.3 and v1.26.70.3. All 191 tests passed in each Gson variant on each run.
- Covered partial block catalogs, alias precedence, input and output bounds, duplicate keys, version selection and nested error paths.
- Built the TeaVM viewer. All 24 Chrome tests passed on rerun. The third-party pack test initially reported missing vanilla controllers and passed unchanged on retry.
