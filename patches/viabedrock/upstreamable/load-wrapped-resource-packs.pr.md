<!-- full-pr-body -->
On a Galaxite lobby join, all 21 packs had a directory above the manifest. ViaBedrock looked only at the archive root and rejected every pack. It also read the server’s subpack choice without using it during conversion.

This uses [CubeConverter at 5f57b23264](https://github.com/AlexProgrammerDE/CubeConverter/commit/5f57b232643d51ee4783d1c43556a32fb64cda75) to find the pack root, overlay the selected subpack and read resources in server order. A root manifest wins. If there is no root manifest, exactly one nested manifest must exist. If the server omits the subpack name or sends an unknown name, ViaBedrock uses the highest performance tier for conversion. If a required pack needs a newer engine, ViaBedrock stops the join. It skips incompatible optional packs. Dependencies never reorder the server stack, even when two packs depend on each other.

CubeConverter’s optional `vv-pack-io` module reads the ZIP central directory, validates entry sizes and checksums, and decrypts files listed in `contents.json` with the server-supplied key and content ID. ViaBedrock still downloads the archive, reports missing files and caches the complete pack before selecting a variant.

CubeConverter reads each resource category on first use and caches it for that stack. It reads both text and compiled MCB particles. Manifests and resource files accept trailing line and block comments, including the cases [Peaks2000 reported in #527](https://github.com/ViaVersionAddons/ViaBedrock/pull/527). A second JSON document still fails validation. For client entities it selects the highest compatible version in each pack before merging descriptions, so an override can replace one alias without losing inherited scripts.

This removes twelve definition classes. Callers use `ResourcePackStorage.resources()` for attachables, biomes, blocks, entities, fog, models, particles, render controllers, sounds and item textures. Pack providers now take `PackManifest.Id` in place of `ResourcePack.Key`. The wire format stays `uuid_version`.

When two packs define the same geometry identifier, the higher pack wins even if one model uses the legacy format and the other uses the modern format. The entity and attachable exporters ask CubeConverter for the geometry and texture pairs they use. Both exporters skip variants with missing or unreadable textures, empty geometry or coordinates that cannot fit a Java model. Attachable keys match item lookup, so a usable default model takes priority and an incomplete one leaves the item icon available. For custom entities, CubeConverter runs pre-animation before selecting models. When the last render controller switches off, ViaBedrock removes the previous model. Entities with a Java mapping still use the Java renderer.

Item, entity and attachable exports use the color layer from Bedrock texture sets. A reference resolves inside the pack that defines the set, even when a higher pack contains an image with the same filename. A uniform RGBA color becomes a one-pixel PNG. Missing or corrupt normal, height and material maps leave the color visible. A corrupt winning image no longer exposes a different format or a lower pack. Incomplete fog distances leave the fallback color in place, and invalid gameplay components no longer hide item icons.

Glyph conversion uses CubeConverter’s character rows and cell heights. This covers lowercase filenames and the last Unicode bitmap page. Unreadable pages are skipped, so a broken sheet cannot stop pack conversion. Directory packs use the same file view as archives. The optional `image-io` module decodes PNG, JPEG and TGA images on demand and can reuse the original PNG bytes.

`getTexts()` returns CubeConverter’s cached English language table. Raw lookup preserves empty translations and falls back to ASCII case-insensitive keys. ViaBedrock decodes item components from network NBT. CubeConverter applies the removals and replacements to a separate item map, so one registration cannot change the pack definitions for another session.

## Verification

After merging ViaBedrock main, I ran `clean build validateMappings` against the pinned JitPack artifacts. All 33 resource-pack regression tests passed when I ran the StackAnvil fixtures separately against this PR. The in-game comparisons below are from earlier revisions.

The archive tests cover stored entries with data descriptors, corrupt checksums, false entry sizes and the 1 GiB expansion limit. A private Enchanted archive with 58 files reproduced the original reader failure. The replacement loaded all 58 files and reached the hub UI.

I compared four local server stacks with Bedrock 1.26.70.3. The client used the requested subpack when it existed and chose a default for empty and unknown names. When two versions shared a UUID, both contributed resources and the first stack entry won conflicts. The client accepted the string icon name `"42"` and ignored the number `42`.

I replayed nine more local stacks through CubeConverter. Bedrock selected tier 5 even though it reported tier 4 at login. It rejected a required pack with a minimum version of 1.99.0 and loaded the 1.21.0 control. I also checked duplicate item paths, mixed-case item identifiers and partial terrain texture arrays.

On the previous revision, I ran `build`, `validateMappings` and the unchanged manifest test from #527 against the published 2.9.6 JitPack artifacts. The reader produced identical trees for all 6,588 text JSON files from Bedrock 1.26.70.3’s resource and skin packs with and without added trailing comments. This comparison excludes 215 binary MCB files. The mapping tools now use the main runtime classpath so they can load the ZIP reader’s dependencies. StackAnvil regression tests cover Java entity priority, attachable lookup, language lookup, raw translation bytes, item icons, cooldown overrides, texture set references and uniform colors with transparency.

The captures below compare main with the earlier 2.6.2 revision of this PR. For both builds I used the same [upstream Bedrock add-on](https://github.com/ViaVersionAddons/viafabricplus-bedrock/tree/12606c82813f8e12152c760d5ae6ccad31ea5c60) with only the dependency configuration changed. I started each join with an empty pack cache and accepted the server packs.

**Galaxite** · Main reported `Missing manifest.json` for all 21 packs and was still joining after a minute. With this change, ViaBedrock cached all 21 packs and reached the lobby on two separate joins. The logo and game signs appeared both times.

| Before | After |
| --- | --- |
| ![Main still shows Joining world after accepting the Galaxite packs](https://github.com/user-attachments/assets/2013af12-8705-4bcf-944b-d09f9dba5d42) | ![Galaxite lobby with the logo and game signs after accepting the packs](https://github.com/user-attachments/assets/334be4a2-b6fc-40f6-99fd-03b0c4becfc9) |

**CubeCraft** · Both builds loaded the packs. The game signs, snowman and character models looked consistent in this view.

| Before | After |
| --- | --- |
| ![CubeCraft on main with the EggWars and Bed Wars signs and lobby models](https://github.com/user-attachments/assets/53ebfe2b-2189-48e9-b1c7-1803579cc206) | ![The same CubeCraft signs and models with CubeConverter 2.6.2](https://github.com/user-attachments/assets/44391583-953e-4d88-9610-a44e36b0e4b8) |

I ran the regression tests separately in StackAnvil and checked synthetic encrypted packs in CubeConverter with both Gson variants. Fixtures cover wrapped archives, ambiguous manifests, client `.mcpack` edits, subpack fallback, server priority and cyclic dependencies, versioned entity overrides, sound playback and model selection. I also converted synthetic packs with missing textures, corrupt images, empty models and overflowing cube coordinates. The exported ZIPs retained the item icon and valid alternate models. Separate fixtures combined malformed atlas entries, corrupt glyph pages and invalid normal maps. Valid icons and glyphs survived, and the material color remained visible.

Created with GPT-6.3 Astra in Codex.
