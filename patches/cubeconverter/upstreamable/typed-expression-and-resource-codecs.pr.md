<!-- full-pr-body -->
Particle hosts had to convert individual JSON fields between Gson variants and repeat the same parsing before compiling MoLang. They can now consume constants, scripts, vectors and typed billboard settings directly. The host still controls script compilation and evaluation.

The resource library discovers definitions before decoding them and carries the source version into each selected reader. The Java importer decodes elements before resolving group membership and texture aliases. Animation tracks share endpoint handling, and item components, skin packs and render controllers share collection and shorthand readers.

Consumers of the unreleased particle and resource APIs should use `ParticleBillboard` and `ResourceLibrary.ResourceSchema`. The build version is set to 2.1.0 for testing before tagging.

## Verification

- Built and published to Maven Local with Bedrock samples v1.21.80.3 and v1.26.70.3. All 224 tests passed per Gson variant on each version.
- Ran 24 viewer JVM tests and 24 browser tests against the TeaVM build.
- Added cases for masked UVs, custom direction recovery, skin indices, independent validation paths and lazy versioned resources.

Created with GPT-6.3 Astra in Codex.
