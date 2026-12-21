# Allow the first face on an imported Java element

The metadata merge assumed an imported element already had a faces object. Skip that merge when there are no original faces.

The test adds a north face to a faceless element, compiles it, and checks its texture and the original shade flag.

Both the standard and vv-json suites passed on this branch with 89 tests each.

Created with GPT-6.3 Astra in Codex.
