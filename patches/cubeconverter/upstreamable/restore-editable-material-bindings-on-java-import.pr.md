# Restore editable material bindings on Java import

Recognize the `#material_` aliases written by the exporter. Keep unreferenced keys and unrelated face metadata intact.

The regression edits a shared binding, clears it, and checks the directional fallback, face tint, and source JSON.

Both the standard and vv-json suites passed on this branch with 89 tests each.

Created with GPT-6.3 Astra in Codex.
