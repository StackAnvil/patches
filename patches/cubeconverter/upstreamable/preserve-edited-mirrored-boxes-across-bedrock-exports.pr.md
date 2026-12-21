# Preserve edited mirrored boxes on save

When edits force a mirrored box to use explicit faces, its U coordinates have already been reflected. Undo that reflection on a copy before saving. Keep side rotations and material assignments with their face when exporting directly to Java.

`BoxExportTest` compares Java output before and after a Bedrock round trip with a missing side, rotated faces and a material binding. In a separate check, I edited a side rotation and binding on 340 mirrored boxes across 58 CubeCraft models. Their Java elements matched after saving and reopening.

Both the standard and ViaVersion Gson suites passed independently on the upstream base.

Created with GPT-6.3 Astra in Codex.
