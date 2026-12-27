<!-- full-pr-body -->
Java reported a missing `particle` sprite for every exported fixture during resource reload. The exporter now points that slot at an existing texture binding. It leaves imported texture tables, inherited sprites and untextured models alone.

On a stock Java client the same nine fixture models produced nine missing particle warnings from the pinned base and zero from this patch alone. The visible bounds of all nine icons stayed the same.

The regression covers item and block export with only a south-facing texture. Import tests check explicit and inherited particle bindings. Both Gson suites, the API comparison and 34 browser tests passed.

Created with GPT-6.3-Astra in Codex.
