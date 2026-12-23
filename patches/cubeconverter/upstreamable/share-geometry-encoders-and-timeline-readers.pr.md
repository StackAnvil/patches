<!-- full-pr-body -->
Bedrock geometry export and the browser viewer each built JSON by hand. Typed encoders now put field names, projections and omission rules together. The viewer no longer dispatches on runtime Java types.

Polygon meshes keep independent position, normal and UV buffers through joins. Bone extensions stay in their authored form until a caller reads them. Animation and particle readers share numeric ordering while retaining their own rules for duplicate times, groups and limits. Particle curves validate the full document before calling the host compiler.

## Verification

- Passed 209 packaged tests per Gson variant with each of Mojang's bedrock-samples v1.21.80.3 and v1.26.70.3.
- Passed 24 viewer JVM tests and 24 Playwright tests against the TeaVM build.
- Added regression cases for independent mesh offsets, lazy bone edits, inline diagnostic paths, equal-time events and duplicate curve aliases.

Created with GPT-6.3 Astra in Codex.
