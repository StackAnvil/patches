<!-- full-pr-body -->
Java reported a missing `particle` sprite for every exported fixture during resource reload. The exporter now points that slot at an existing texture binding. It leaves imported texture tables, inherited sprites and untextured models alone.

The regression covers item and block export with only a south-facing texture. Import tests check explicit and inherited particle bindings. I also ran both Gson suites, the API comparison and the browser tests.

Created with GPT-6.3-Astra in Codex.
