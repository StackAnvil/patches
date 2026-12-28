<!-- full-pr-body -->
A malformed culling file could replace valid rules from a lower pack. This left faces visible or hid them against the wrong neighbor.

Select the schema by file version, reject unknown fields and incomplete or repeated parts, and recognize mixed-case conditions. Pack files need a version. Callers that supply unversioned fragments directly can still use separate cube and face filters.

I compared the [versioned schemas](https://github.com/Mojang/bedrock-samples/tree/v1.26.70.3/metadata/json_schemas/client/block) with the native loader. In Bedrock 1.26.70.3 I placed custom panels against air, redstone blocks and copies of themselves. A separate control panel distinguished files the client rejected from valid rules that left a face visible.

The reader matched all 208 in-game cases. Cube indices require integer tokens. The client accepts the numeric version `1.21` but rejects `1.210` and `1.21e0`, so the reader preserves the spelling of numeric versions.

Both the plain and relocated JSON tests pass, including the per-file rule limit and lower-pack fallback.

Created with GPT-6.3-Astra in Codex.
