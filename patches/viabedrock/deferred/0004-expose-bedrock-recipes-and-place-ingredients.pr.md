# feat(crafting): expose Bedrock recipes and place ingredients

## Purpose

Display representable crafting-table recipes from Bedrock data with stable Java IDs and honor unlock events. Place ingredients through server-authoritative item stack requests, using tracked network IDs and recipe counts. Show a ghost recipe when ingredients are unavailable.

## Design constraints

Resolve native ingredient descriptors and connection-owned item definitions before matching. Keep search, unlocks, availability, placement, and output construction separate. The server owns the final craft.

## Validation and remaining limits

Regression coverage includes `NativeFurnaceOptionsTest`, `CookingRecipeAvailabilityTest`, `CookingRecipeInputsTest`, `CookingRecipeSourcesTest`, `CraftingCursorTest`, and `InventoryTransferBatchTest`.

Registered zero-slot and all-empty recipe templates are excluded before availability reads source collections.
They preserve selected-output fallback and later valid candidates without accessing retired inventory sources.
The regression fails before the guard. Existing 1.26.51.1 executable availability fixtures retain their valid-recipe results.
This defensive Java admission does not establish new 1.26.60 live availability or screen parity.

Official Bedrock 1.26.60.5/BDS 1.26.60.6 captures establish manual output pickup and Shift-click behavior for planks, cake, and honey blocks.
Manual requests keep CraftResults times one, select primary output before returned containers, and use Take for cursor output.
Right-click crafts once. Shift-click fills inventory through linked stack-sized requests in one packet.
Capacity sums compatible inventory stacks. Returned containers merge before empty slots and drop from created output when they do not fit.
Player and workbench tests exercise the shared handler, predicted identities, returned-container placement, cursor preservation, and rollback.
The two-request Shift-click regression requires one full Java refresh while retaining linked native requests and per-request predictions.
Installed direct and ViaProxy checks match the native manual requests and authoritative quantities for the [documented controls](../../../docs/native-player-inventory.md).

Controlled native recipe and naming references cover their declared boundaries. Complete installed player/cooking controllers and arbitrary recipe admission remain unfinished.

The [owning patch](0004-expose-bedrock-recipes-and-place-ingredients.patch) retains implementation rationale and versioned evidence.

Creative descriptor parsing uses the same connection-owned Item construction as inventory descriptors.
The packet regression retains potion metadata and definition identity without inventing a Block association for wire runtime zero.
It also reads secondary search text and preserves packet alignment after empty group icons.
Associated Blocks at runtime zero retain their separate constructor regression.

Initialize the player inventory profile from the original 1.26.60.5 constructor.
Its fields start with Search, Crafting, filtering off, and automatic layouts.
Ghidra connects these fields to their named NBT keys, controller reads, and packet-307 producer.
Four original-instruction controls reproduce the writes and retain surrounding bytes.
Java filter edits preserve the native tabs and automatic layouts.
Later packets retain their explicit raw values.

Cooking search retains raw text per station family and filters only the Search tab through native item names.
Optional query messages share recipe request ordering and reject stale openings, snapshots, and withdrawn capabilities without transfers.
Core regressions cover filtered publication, repeated edits, category lists, clearing, reopening, family independence, and old recipe authority.
Official Bedrock 1.26.60.5 integrated-world desktop controls establish the observed search and retention behavior.
Other input modes, cross-connection query lifetime, and complete installed cooking screens remain unverified.

Held quantity selection retains its source across the initial pickup, cursor return, and partial pickup.
Core waits for pending inventory responses and uses the confirmed stack IDs for each transfer.
Regressions cover delayed initial and return replies, rejection, capacity, reopening, and explicit retirement.
The full core build passes 2,173 tests with 177 skipped tests.
Client hold timing, previews, and installed direct/proxy controls remain unfinished.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/deferred/0004-expose-bedrock-recipes-and-place-ingredients.patch#L6-L999)
