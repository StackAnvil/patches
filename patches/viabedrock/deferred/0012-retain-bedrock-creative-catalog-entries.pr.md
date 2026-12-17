# Retain native creative entries

## Creative-menu drops

Java 26.3 emits `SET_CREATIVE_MODE_SLOT` with slot `-1` for creative-menu drops. The previous handler rejects this slot. Translate it into native creative craft, results, and drop actions from created-output slot 50. Preserve unrelated held items.

[Geyser implements the same native flow](https://github.com/GeyserMC/Geyser/blob/master/core/src/main/java/org/geysermc/geyser/translator/inventory/PlayerInventoryTranslator.java). Tests decode actual Java drop packets for stone and polished blackstone pressure plates. They cover single items, full stacks, pending-close queues, and invalid stack limits.

Live server-given plate drops already work in creative and survival mode. The native BDS catalog also preserves the plate runtime identity. This change targets the separate creative-menu packet path.

The updated ViaProxy build passes a category-menu Q control for a stone pressure plate. BDS also accepts a polished blackstone pressure plate dropped outside the creative catalog. Both controls use the repaired slot `-1` path.

## Creative action admission

Check cached raw player mode before accepting a direct creative packet.
Only `Default` inherits the level mode for this permission; the Java display mode does not grant access.
The shared helper is compared against 40 original actor getter observations.
Actor construction and delivery of those cached fields remain separate controls.

Validate incoming stacks through the destination provider with their whole transfer count.
Reject creative catalog drops with nonzero typed lock bytes.
These checks run before temporary inventory opening.
After opening and source refresh, replacement or clearing requires discard permission and a stack network ID.
Refused operations create no request or predicted change.

Action tests cover raw-mode differences, destination equipment and count rules, typed locks and rejected-response restoration after a mode change.
The full build passes 2,910 tests; the packaged core passes 68 focused checks and rejects 32 deliberate regressions by value.
Those packaged totals include earlier permission, identity and armor controls.

See [the native discard reference](../../../docs/native-player-inventory.md) for evidence and limits.
The new controls do not establish complete creative catalog production, created-output ownership or live acceptance of these permission changes.

## Live creative picker control

The current build completes a real E-key creative opening through ViaProxy and Bedrock 1.26.51.1.
Physical inventory-tab inputs preserve locked items after refused edits.
A physical catalog selection and hotbar placement sends CraftCreative, CraftResults and Place, then receives Success.
Client and core snapshots agree on the resulting item.
The ordinary Java picker remains installed; these observations do not establish the authored native player controller.
Physical refusals do not independently identify whether client or core admission stopped each operation.

See [the complete E-key control](../../../docs/native-player-inventory.md) for artifact verification, response counts and remaining limits.

## Bound player recipe model

`PlayerRecipeModel` binds the five progressive collections to the connection's registered recipe callbacks.
Categories read current abilities, unlocks and source counts.
Search retains its installed mode until an explicit policy reinstallation.
Category grouping captures Instabuild during construction, while search remains flat.

The model owns raw query bytes and a selected-output copy.
Equal raw bytes retain selection and the existing collection snapshot.
Every raw change clears selection and refreshes search immediately, including case changes and changes after a NUL.
This refresh preserves population cursors and dirty tabs.
Policy reinstallation preserves source rows, grouping and header expansion.

`NativePlayerRecipeState` constructs the real model for an installed E-key opening, including while its native acknowledgment is pending.
The read-only context uses cached player sources and the connection's actual recipes.
The acknowledgment preserves the model, query, selected output, and captured ability policies.
Acknowledged container identity and generation still control item actions.
A workbench model retains its exact container generation.
Retired openings cannot read replacement sources or retire a later workbench model.

The connection retains the raw search query when an opening retires and supplies it to the next fresh model.
Native 1.26.60.5 controls establish reopening and workbench-to-player retention.
Lifecycle regressions cover reused containers, query replacement and clearing, connection separation, and refusal of retired-model edits.
See the [inventory reference](../../../docs/native-player-inventory.md) for installed validation and remaining lifetime limits.

The constructed player profile starts with Search, Crafting, filtering off, and automatic layouts.
Later server packets replace all five fields, including explicit zero tabs.
The backend reads the current profile rather than retaining the controller's transient filter flag.
A regression opens without an options packet and observes the populated Search source.
An explicit zero-tab packet then replaces the profile without replacing the model.
Fresh-world direct and ViaProxy controls retain all 1,980 items across two openings, with no inventory-options packet in either journal.
Both installed add-on hashes match the current build.
Source, recipe, unlock, ability, rule, and preference changes invalidate the retained collections.
Catalog replacement refreshes source collections while preserving the backend's installed policies and owned query.
The state publishes the retained rows and full item previews through a bounded, compressed protocol-2225 snapshot.
The view adapter can expand a fixed recipe-grid window while retaining every source row and item preview.
Local windows preserve original recipe IDs, all real menu slots, and the authoritative snapshot revision.
A 2,000-row Creative regression covers distant windows and exported-program round trips.
Each snapshot carries its opening, container generation, revision, and both independent native layouts.
Search and preference commands can use a pending opening. Item requests require the acknowledged generation.

The reference uses Bedrock 1.26.51.1, build 51061372, protocol 2193.
The original collection constructor, stored search callbacks, query setter, selected-stack operations, normalization, complete collection refresh and recipe counter execute together.
All 224 transitions match query ownership, selection retention, eligible counts, item order and producer call counts.
The controls vary installed and current abilities, filtering, raw edits and explicit reinstallation.
They include invalid UTF-8 bytes and queries beyond inline string capacity.

The probes supply model and map backing, four source rows, an empty grouping registry, actor and recipe backing, text producers and CRT services.
Native collection buffers and query temporaries return to the retained allocation baseline after their explicit destruction.
These controls do not establish complete backend registration or controller lifetime.
Current 1.26.60.5 constructor and controller instruction mapping confirms the captured fields and initial filtering value.
It does not establish native construction timing relative to the network acknowledgment or frame-level population timing.
Unpositioned pending player contexts retain the documented fallback crafting tags.
The add-on retains snapshot identity and buffers search edits while a command awaits its reply.
Player snapshots include both real Help graphs and their translations.
The current native callback selects How to Play topic 5 for Survival and Encyclopedia topic 47 for Creative.
A physical 1.26.60.5 capture confirms the Survival Your First Craft topic.
Translated Help paragraphs replace both plain text and rendered components, preserving the native color palette.
Program round trips retain these components and navigation labels from authored topic and category variables.
Player inventory delegates export and resolution to the [shared Help contract](../upstreamable/0095-share-native-ui-programs-and-resources.pr.md).
Complete glyph appearance and broader Help lifetimes remain unverified.
Complete installed action and screen parity remain unfinished. The Survival bulk validation below covers selected recipe boundaries.

The retained model exposes output quantity separately from availability and action admission.
Candidate recipes share source consumption in priority order. Count reads retain the native crafting-input, cursor, and player-inventory order.
Creative counts follow the current game mode, independently of the model's captured Instabuild policies.
A 1.26.60.5 capture supplies observed totals of 44 planks, three crafting tables, and four chests.
The last example crafts three chests when Shift-clicked, so the displayed total is not an action quantity.
Targeted tests cover these totals, candidate overlap, live source changes, game-mode inheritance, and retired openings.
These controls do not execute the complete native cache wrapper or establish installed player-screen parity.

Five lifecycle regression cases exercise pending source changes, retained search policies, stale acknowledgments, profile/catalog updates, and same-object workbench reopening.
These tests establish Java ownership and observable collection state; they do not establish complete native screen parity.

Creative catalog cells use the current effective game mode for permission.
They remain active without recipe ingredients, while retained availability and captured search policies stay unchanged.
The Bedrock 1.26.60.5 background callback bypasses recipe-disabled colors in Creative.
A protocol-2225 native capture selects a trapped chest through CraftCreative and takes the resulting stack to the cursor.
Current native background controls cover explicit and inherited Creative modes.
A snapshot regression checks active Creative cells without ingredients and restores recipe restrictions in Survival.
A live add-on check removes the red disabled backgrounds.
The picker validates the full cursor stack before transfer admission while preserving the unit-sized native craft result.
Request regressions cover stack sizes one and 64, cursor prediction, and the restoration snapshot.
Official Bedrock 1.26.60.5 local-world controls establish primary stack take/discard and secondary one-item take/discard.
Both held-item cases cover same and different catalog identities.
Shift-left-click and Shift-right-click preserve the cursor and add a full stack through inventory destinations.
Native controls establish global merge priority, ascending hotbar then main-inventory order, partial capacity, and a full-inventory no-op.
These controls establish visible behavior, not original native request bytes.
Regressions cover quantities, split destinations, cursor preservation, unconfirmed stacks, discard admission, capacity, and rejection rollback.
Unchanged Java Creative slot echoes retain the original stack and network ID instead of creating a replacement.
The comparison includes count and the complete native wire snapshot.
Regressions cover open and closed inventory contexts, and retain real replacements for changed counts or user data.

Installed direct and ViaProxy controls each complete 14 server-accepted requests for these catalog actions.
The controls cover one-item quantities, cursor preservation, split bulk placement, partial capacity, and full-inventory no-op.
Reopening preserves both stacks without Creative replacement requests.
Both installed add-ons and the running proxy match the rebuilt artifact hashes.
The catalog-only toolbar also accepts full-stack destruction through a separately advertised optional channel.
Official Bedrock 1.26.60.5 local-world controls cover Shift-left, Shift-right, an occupied cursor, and an empty hotbar slot.
The same input moves the stack into main inventory in the inventory-only layout.
The matching `inventory_screen.json` maps the Creative toolbar auto-place input to `button.container_auto_destroy`.
The backend requires the current acknowledged opening, generation, revision, Creative toolbar layout, network ID, and discard permission.
Regressions cover rollback, cursor preservation, pending requests, layout restrictions, typed locks, and stale generation rejection.
These native controls establish visible behavior; original native request bytes remain unverified.
Installed direct and ViaProxy controls each complete seven server-accepted requests for hotbar destruction and inventory-only transfer.
Both routes preserve the occupied cursor, leave empty slots unchanged, and retain the resulting inventory after reopening without Creative replacement requests.
The installed add-ons and proxy match the rebuilt artifact hashes.

Survival catalog bulk actions plan shaped and shapeless requests from the server recipe results, including returned containers.
The planner uses the first ingredient allocation round and caps each request at one primary output stack.
Native 1.26.60.5 and BDS 1.26.60.6 controls establish capacity admission before consumption, split placement, and cursor replacement.
With one free inventory item-space, native drops an incompatible or full held stack after partial placement and takes the remainder.
Request/state regressions cover descriptors, changed-slot references, grid sources, capacity, cursor preservation, and rejection rollback.
A placeholder-recipe regression retains the following valid plan and leaves the source inventory unchanged.
Output quantity counting also skips zero-slot and all-empty placeholders, preserving later valid candidates instead of interrupting recipe-cell construction.
The quantity regression fails with the previous unguarded counter call.
Ordinary named ingredients retain resolved recipe metadata. Tag and Molang ingredients use the selected source descriptor.
A real registry regression covers named wildcard logs and sticks alongside concrete tag-selected planks.
Installed direct and ViaProxy controls each complete 11 server-accepted requests with matching normalized structures across routes.
Three requests per route match the native fixtures field for field after stack-ID normalization.
Both routes also consume player grid slot 28, craft one wooden sword, and retain output after reopening.
Installed add-on and proxy hashes match the rebuilt artifacts. Both recordings and their owned cleanup finish normally.
Native 1.26.60.5 cake and honey controls cover returned-container placement and primary cursor output with two recipe results.
Request/state regressions cover six cakes returning 18 buckets, merging across bucket chunks, bottle overflow, and rejection rollback.
Installed direct and ViaProxy remainder controls each complete six server-accepted requests. Three craft requests per route match the native cake and honey captures field for field after stack-ID normalization. Authoritative responses confirm returned-container placement and primary cursor output. Both routes retain the completed output after reopening. Installed artifact hashes match the full rebuild.
Broader recipe families, more than two outputs, live rejection controls, and complete native screen parity remain unfinished.

Player and workbench graphs receive their tab and layout indices from the protocol-2225 enums.
The native inventory graph references these controller variables in forced toggle indices.
Missing variables resolve to null and make category clicks request index zero.
Screen regressions click category and layout controls through exported programs in both inventory layouts.
These authored control indices remain independent of the selected profile values.

Storage filter bindings belong to the retained item definition. Name and item-tag filters use the existing descriptor matcher, with banned matches taking precedence. The version-matched native map controls establish `tags`, `name`, then `item_tag` precedence and deferred auxiliary handling. Expression bindings require an explicit supported language context; the live caller does not infer that context from raw component data. Unsupported predicates leave the complete binding unavailable.

Ordinary Java bundle insertion applies available filters and nesting rules before prediction. Regressions cover both insertion directions, accepted and rejected items, descriptor auxiliary values, and retained definitions sharing a numeric ID.

The native bundle action session resolves current server-owned roots and physical containers, then submits the native transfer plan through the ordered request tracker. Each transfer captures its intermediate prediction and chains changed-slot request IDs, including emptied slots. A rejected incoming item can still submit preparation requests. Extraction remains independent of insertion weight metadata. Boundary tests cover out-of-order acceptance, rejection, unavailable filters, replacement owners, failed sends, authoritative updates, and reopening with a new crafting grid. The add-on sends desktop gestures through the publication-bound transport below. Full controller composition and native wire grouping remain unfinished.

Desktop state 1 uses separate bundle predicates from touch state 45. Original controls cover 288 transition cases and 24 insertion-handler cases for input modes 1/3, tooltip modes 0/2, and absent retained primary sources. They establish activation entry and cursor/clicked source ownership with supplied model and admission services. The session exposes default extraction separately and tests its Take request, partial cursor merge, authoritative response, and full-cursor no-op. These instruction controls do not establish complete controller composition or rendering parity.

The optional bundle-input channel accepts a displayed collection/index and input kind against the current opening, generation, revision, and shared recipe-command sequence. All item data and physical container references come from retained server state. Source, nested-content, and owner changes refresh the publication even when recipe previews stay unchanged. Boundary regressions cover stale inputs, late dynamic-container arrival, shared replay protection, and sparse workbench request slots with rejection rollback. Twenty-four additional original state-1 controls establish empty-cursor secondary extraction in tooltip mode 2; supplied admission and model services remain explicit limits. Installed direct/proxy controls verify selected desktop gestures; see the [inventory reference](../../../docs/native-player-inventory.md) for scope. The optional bundle-result reply preserves the original v1 player-result format for older clients. It distinguishes an attempted insertion failure from stale or unavailable input, so only the former requests failure audio. Successful insertion and default extraction request their native events; failed extraction stays silent. Protocol 2225 metadata supplies explicit binary values 446 (`bundle.insert`), 447 (`bundle.remove_one`), and 533 (`bundle.insert_fail`). Original Bedrock 1.26.60.5 handler, sound-helper, and position-helper controls establish level dispatch at the actor AABB center. Packet regressions cover negotiation and unavailable, failed, and successful outcomes. Installed direct and ViaProxy controls each observe seven matching native level events and decoded PCM channel starts, including a full-bundle insertion failure. Their fourteen submitted item requests receive successful server responses; the local capacity rejection submits no item request. Audible comparison, live server rejection rollback, and complete controller composition remain unverified.

Selected extraction uses a separately negotiated version-2 channel. The original version-1 input remains unchanged.
Core resolves the displayed cell through the published bundle layout and retains physical slot identities through the existing request owner.
Regressions cover sparse slots, padding, the hidden-items label, full-grid cells beyond index 63, stale contents, and rejection recovery.
Cooking bundle commands retain the complete six-field source and share search, recipe, and hold request ordering.
Station aliases resolve physical slots without admitting crafting collections. Dynamic bundle contents retire old publications.
Regressions cover all source fields, rejection restoration, replacement openings, request replay, and replies that retain current authority.
Installed selected-cell extraction and native multiplayer grouping remain unverified.

Player and workbench views retain authored binding state for one opening. ONCE labels keep their first count across updates and empty slots, while always-bound labels follow current values. Reopening starts fresh. Original 1.26.60.5 binding-condition instructions and compiled resolver controls support this contract. A Linux-hosted native 1.26.60.5 player inventory keeps the first count through 2, 5, empty and 7, then shows 7 after reopening. The normal inventory panels remain visible, and the original screen retains its cache declaration. This validates the observed player binding lifetime, not complete rendering parity. The regression covers both families, and the full stack build passes. The installed add-on also preserves the first count across updates and empty slots, resets it on reopening, and retains the normal panels and the four resource-layer probe panels. Native workbench rendering, focus and collection recycling, and the original inventory reports remain unverified.

In the survival All recipes view, category tabs now reflect registered unlocked outputs independently of the current crafting grid. The paired 1.26.60.5/protocol-2225 native/add-on recordings have matching creative/item registry bytes, matching semantic recipe order and unlock sets, and matching abilities with Instabuild false. Native shows Construction, Equipment and Items tabs, while the add-on previously hid the first two because their unlocked recipes need a workbench. A production control reproduces that count/visibility boundary. The fix preserves current owner recipe tags, unlock gating and the Instabuild bypass; grid-qualified rows, crafting previews and request checks retain their existing policy. Creative and craftable-only tab paths are unchanged. The representative regression rejects the 3x3 rows/previews in a 2x2 opening even with enough ingredients, admits the small preview, keeps locked Nature absent, and checks the unaffected filtering/ability paths. It fails on the baseline. Focused UI, player recipe, cooking and opening-lifetime tests pass (336 tests, 14 skipped), with Checkstyle clean. The combined full build also passes (core 2,595 tests, add-on 1,749, no failures). An installed add-on recheck shows all three category tabs. Construction and Equipment have empty grids, while Items has two entries. The earlier native capture establishes the three visible tabs. Native category contents remain unverified.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/deferred/0012-retain-bedrock-creative-catalog-entries.patch#L6-L674)
