<!-- full-pr-body -->
A texture width of zero could produce NaN in Java UV coordinates. A cube without drawable faces also produced a separate model with an empty element list.

Use the existing Bedrock default for each invalid dimension. Reject invalid dimensions in manually constructed models before division. Skip empty parts and keep planes that have a single face. Callers that count exported parts can now receive fewer models.

Both Gson builds passed regression tests for invalid dimensions, sparse faces, and empty cubes. The combined build also converted 848 models from the CubeCraft recording. The invalid dimensions test uses a synthetic fixture.

Created with GPT-6.3 Astra in Codex.
