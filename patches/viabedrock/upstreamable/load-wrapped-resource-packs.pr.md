<!-- full-pr-body -->
On a Galaxite lobby join, all 21 packs had a directory above the manifest. ViaBedrock looked only at the archive root and rejected every pack. It also read the server’s subpack choice without using it during conversion.

This uses [CubeConverter 2.3.0](https://github.com/AlexProgrammerDE/CubeConverter/releases/tag/2.3.0) to find the pack root, overlay the selected subpack and order dependencies. A root manifest wins. If there is no root manifest, exactly one nested manifest must exist. An unknown subpack falls back to the base files. Missing dependencies outside the server stack are ignored, and cycles are rejected.

ViaBedrock still opens ZIPs, decrypts files and saves the complete pack before selecting a variant. CubeConverter reads each resource category on first use and caches it for that stack. For client entities it selects the highest compatible version in each pack before merging descriptions, so an override can replace one alias without losing inherited scripts.

This removes nine definition classes and their storage getters. Callers now use `ResourcePackStorage.resources()` for attachables, biomes, blocks, entities, fog, models, particles, render controllers and item textures. ViaBedrock still applies network item overrides and builds the Java assets.

I built the production diff against upstream main and ran the regression tests separately in StackAnvil. Fixtures cover wrapped ZIPs, ambiguous manifests, client `.mcpack` edits, subpack fallback, dependency order and versioned entity overrides. I haven't repeated the live Galaxite join with this revision.

Created with GPT-6.3 Astra in Codex.
