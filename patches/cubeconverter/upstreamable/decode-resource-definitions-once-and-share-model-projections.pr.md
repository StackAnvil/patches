<!-- full-pr-body -->
Controller consumers had to reopen each state’s JSON to find its effects. Block export matched a second walk of the source cubes to an item model by position. Both paths could drift as the readers changed.

Controller states now include their events, and block export records the source as each element is emitted. The viewer uses typed resources and keeps unused clips and controllers lazy. Flipbooks, atlas groups, version rules and inheritance policies live alongside their format definitions.

Object editing now requires `ObjectCodec`. Callers should recompile and update direct construction of controller states, flipbooks and atlas tiles. Hosts still choose their limits.

## Verification

- Ran the upstream build with Mojang Bedrock samples v1.21.80.3 and v1.26.70.3. All 221 tests passed for each JSON variant on both versions.
- Ran all 24 viewer JVM tests and compiled the TeaVM browser build.
- Added regression coverage for controller budgets and events, skipped cubes, frame order and independent diagnostic paths.

Created with GPT-6.3 Astra in Codex.
