Show block items as their Java item when the session block palette has no state for them. A host can list experimental block items in its item registry and creative list without enabling their blocks. ViaBedrock then found no Java item for them, showed the unmapped fallback, and logged "Missing block for block item" at join.

Without a block state, the item now uses the Java item that all of its known block variants map to. If the variants map to different Java items, as slabs do, the item stays unmapped. The Bedrock runtime ID stays unset, so the palette and creative network ID do not change.

Credit: Peaks2000 found the symptom and the shared mapping approach in their ViaBedrock fork (79bbaad2b).

Validation: `BlockItemMappingTest` covers a missing block with agreeing variants, with disagreeing variants, and a normal state lookup.

Limits: not checked against a live host that enables only the experimental items.
