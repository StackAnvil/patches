<!-- full-pr-body -->
Editing a Java model used to require separate lists of which fields to replace and which extensions to keep. Object codecs now track those fields, including aliases and inline fragments. The preview resolves texture references from the editable model, so it follows material changes without reopening the source JSON.

Legacy geometry keeps typed meshes through inheritance and applies each source's texture dimensions before joining them. The skin migration declares which fields move into the description and which defaults cubes inherit.

The viewer delegates ordered resource selection to the library. It still owns the target version and its preview metadata. Particle hosts can read grouped events before decoding leaf actions, keeping inactive expressions out of compilation.

## Verification

- Passed 216 packaged tests per Gson variant with each of Mojang's bedrock-samples v1.21.80.3 and v1.26.70.3.
- Passed 24 viewer JVM tests and 24 Playwright tests against the TeaVM build.
- Added cases for alias cycles, stale rotation fields, variant edits, multi-layer meshes, controller versions and particle actions.

Created with GPT-6.3 Astra in Codex.
