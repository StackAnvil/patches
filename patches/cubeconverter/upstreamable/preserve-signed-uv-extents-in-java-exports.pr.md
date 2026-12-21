# Preserve UV spans beyond the texture bounds

Both ends of a face could collapse to the same edge during Java export. Keep the signed, normalized endpoints so downstream consumers can choose how to handle atlas boundaries. This does not implement GPU texture wrapping.

`ExportValidationTest` checks separate texture dimensions, reversed coordinates and a face entirely outside the texture in both Java conversion paths. I also tested overflow handling. Across 848 CubeCraft models, all 597 out-of-range explicit faces retained their normalized coordinates.

Both the standard and ViaVersion Gson suites passed independently on the upstream base.

Created with GPT-6.3 Astra in Codex.
