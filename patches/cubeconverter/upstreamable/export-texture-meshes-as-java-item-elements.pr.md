# Export Bedrock texture meshes to Java items

Both Java export paths handle [texture meshes](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.26.40?view=minecraft-bedrock-stable). With a texture name alone the result has two cutout faces. Supply `getTextureMeshSprites()` entries to extrude individual texels. Bind distinct layers with the returned item's material map.

All 11 shipped spear, bow and crossbow variants in 1.26.70.3 went from empty exports to one element and one split part each. Using their sprite pixels, both exporters produced 70 to 138 elements per variant, matching independent alpha counts. Consumers that use empty geometry to detect sprite-only bows should check the source bones instead. The regression checks alpha, pivot, depth, hidden bones and input preservation. REA confirmed the native field lookup, not visual equivalence.

Both the standard and vv-json suites passed on this branch with 89 tests each.

Created with GPT-6.3 Astra in Codex.
