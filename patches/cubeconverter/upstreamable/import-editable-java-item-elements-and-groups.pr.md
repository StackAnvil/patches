<!-- full-pr-body -->
`JavaItemModel.fromJson()` returned null for every model. Callers can now edit Java cuboids and compile them again.

Read groups, bounds, pivots, axis and multi-axis rotations, and explicit or implicit UVs. Keep named texture references and extra face properties. Reuse unchanged bounds to avoid rounding fractional coordinates twice.

Both Gson builds passed regression tests for editable elements and fractional bounds. The combined build exported 848 CubeCraft models and imported them again. All 848 produced identical JSON values on the second export. This checks the converter directly. The game does not call the reverse importer.

Created with GPT-6.3 Astra in Codex.
