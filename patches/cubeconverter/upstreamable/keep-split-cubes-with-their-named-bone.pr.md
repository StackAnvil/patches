# Keep the source bone name on split items

Split items replaced the bone name with `parent` while the cube still referenced its real owner. Preserve the direct owner without reapplying the hierarchy.

The regression covers a nested bone. All 20,805 parts from 848 CubeCraft models now point to their exported owner.

Both the standard and vv-json suites passed on this branch with 89 tests each.

Created with GPT-6.3 Astra in Codex.
