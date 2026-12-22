<!-- full-pr-body -->
Java model readers and writers previously tracked field ownership separately. Editing a face could discard extension fields in the rotation object. The new object codec keeps the original JSON until an edit replaces the fields it owns. Nested groups keep their authored order and the first group to claim an element retains it.

The Bedrock readers now share the rules for dependent mesh indices, inherited defaults, exclusive emitter components and typed collection entries. Distinct timeline keys such as `1` and `1.0` survive decoding. The viewer uses the resource index to discover models and clips, and sound catalogs expose metadata before decoding individual samples.

## Verification

- Ran the packaged tests with Gson and ViaVersion Gson against Mojang bedrock-samples v1.21.80.3 and v1.26.70.3.
- Built the TeaVM viewer and passed all 24 Playwright tests.

Created with GPT-6.3 Astra in Codex.
