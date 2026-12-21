# Resolve a modern base in the same geometry document

Legacy `child:parent` entries can now use a local `minecraft:geometry` base through the existing library adapter. This is importer compatibility, with no change to the format written by the client.

The regression checks inherited dimensions and cubes, local precedence, and that the base is emitted once.

Both the standard and vv-json suites passed on this branch with 89 tests each.

Created with GPT-6.3 Astra in Codex.
