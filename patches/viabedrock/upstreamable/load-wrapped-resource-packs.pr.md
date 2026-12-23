<!-- full-pr-body -->
On a Galaxite lobby join, all 21 packs had a directory above the manifest. ViaBedrock looked only at the archive root and rejected every pack. It also read the server’s subpack choice without using it during conversion.

This uses [CubeConverter 2.6.2](https://github.com/AlexProgrammerDE/CubeConverter/releases/tag/2.6.2) to find the pack root, overlay the selected subpack and order dependencies. A root manifest wins. If there is no root manifest, exactly one nested manifest must exist. An unknown subpack falls back to the base files. Missing dependencies outside the server stack are ignored, and cycles are rejected.

CubeConverter’s optional `vv-pack-io` module reads the ZIP central directory, validates entry sizes and checksums, and decrypts files listed in `contents.json` with the server-supplied key and content ID. ViaBedrock still downloads the archive, reports missing files and caches the complete pack before selecting a variant.

CubeConverter reads each resource category on first use and caches it for that stack. It accepts trailing comments in pack JSON and reads both text and compiled MCB particles. For client entities it selects the highest compatible version in each pack before merging descriptions, so an override can replace one alias without losing inherited scripts.

This removes ten definition classes and their storage getters. Callers use `ResourcePackStorage.resources()` for attachables, biomes, blocks, entities, fog, models, particles, render controllers, sounds and item textures. Pack providers now take `PackManifest.Id` in place of `ResourcePack.Key`. The wire format stays `uuid_version`.

The entity and attachable exporters ask CubeConverter for the geometry and texture pairs they use. Glyph conversion looks up pages by number, so it also finds lowercase filenames and page FF. Directory packs use the same file view as archives. The optional `image-io` module decodes PNG, JPEG and TGA images on demand and can reuse the original PNG bytes.

CubeConverter also merges translations, resolves textures in pack priority order and evaluates actor render conditions and arrays. ViaBedrock supplies the entity queries, applies network item overrides and builds the Java assets.

I built the previous production diff against upstream main using the 2.6.1 JitPack artifacts. I ran regression tests separately in StackAnvil and tested synthetic encrypted packs in CubeConverter with both Gson variants. Fixtures cover wrapped ZIPs, ambiguous manifests, client `.mcpack` edits, subpack fallback, dependency order, versioned entity overrides, sound playback and model selection. I haven't repeated the live Galaxite join with this revision.

Created with GPT-6.3 Astra in Codex.
