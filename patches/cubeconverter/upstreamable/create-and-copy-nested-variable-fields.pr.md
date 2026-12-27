<!-- full-pr-body -->
A script that wrote `v.location.x=1` stopped when it tried to read the missing parent. Molang [creates structures on first use](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/molangreference/examples/molangconcepts/molangintroduction?view=minecraft-bedrock-experimental#structs).

Resolve the write path separately. Keep the scalar and children together and share unchanged subtrees when copying a variable. This also handles temporary variables and loop targets. Host objects retain their write permissions.

I ran a 24-actor resource pack fixture on Bedrock 1.26.70.3 and evaluated the same pack through CubeConverter. All texture choices matched, including nested copies, self-assignment, case changes, scalar writes in both orders and missing-field fallbacks.

A second client fixture compared field access on named values, calls and grouped expressions in actor formats 1.10.0 and 1.26.0. All 32 valid paths worked. The parser now rejects the same 64 unsupported forms as the client. Store a query result before reading its fields.

Regression tests cover interpreted, compiled and generated code with map and slot storage. Both Gson distributions, the TeaVM browser build and the standalone upstream build passed.

Created with GPT-6.3-Astra in Codex.
