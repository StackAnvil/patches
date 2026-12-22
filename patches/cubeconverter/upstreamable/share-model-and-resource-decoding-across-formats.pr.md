## Review guide

Start with `JsonDecoder` and `JsonInput`. Particle curves select a decoder by type. Particle rates select known component names in file order. Controller curves keep distinct keys such as `1` and `1.0` until the reader checks for duplicate times.

The format readers remove 260 lines net. The shared codec package adds 91, for a net reduction of 169 production lines. The change adds no dependencies.

## Verification

- Ran the full Gradle test suite against Mojang's Bedrock samples from v1.21.80.3 and v1.26.70.3. All 182 tests passed in each Gson variant on each run.
- Added regression tests for unknown type tags, duplicate remap times, invalid sound weights and dependency paths after filtering.
- Built the TeaVM viewer and ran all 24 Playwright tests in Chrome.
