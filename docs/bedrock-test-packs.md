# Bedrock probe tests

The [probe behavior pack](../test-packs/entity-probe/README.md) prepares a disposable world and reports server results. The integration runner drives the Java client on a private display. Each gameplay case has a run ID, a `prepare` result, and a `verify` result in the Bedrock server log.

Run the entity sweeps and gameplay cases together:

```bash
bun run test:bedrock:gameplay
```

Run only the entity sweeps or gameplay cases with the integration runner:

```bash
bun run test:integration -- --route java-bedrock --entity-probe
bun run test:integration -- --route java-bedrock --gameplay-probe
```

Use `--gameplay-cases` to select cases. This command runs a short movement and block check:

```bash
bun run test:integration -- --route java-bedrock --gameplay-cases movement-left,movement-right,block-break
```

The default gameplay run includes movement, block actions, inventory, creative selection, container transfers, cooking, brewing, enchanting, crafting, equipment, shields, vehicles, item use, entity interaction, maps, commands, respawn, and dimension change. Each case uses a fresh arena so a client-predicted block from one case cannot interfere with the next.

Arena preparation requires a living player, including after asynchronous tick boundaries.
It rejects a dead player before changing their position or resetting health.
The runner must complete an actual respawn before it prepares the next arena.
Resetting a dead player's health through the Script API can prevent BDS from completing the respawn handshake.

## What each case checks

The table lists every case in the default gameplay run. To print every case ID that the runner accepts, pass an unknown ID. The runner stops before it starts any server:

```bash
bun run test:integration -- --route java-bedrock --gameplay-cases list
```

That list also contains the [complex gameplay](#complex-gameplay) cases and the `offhand-block-place`, `custom-*`, and `complex-world` cases of the [Geyser route](#geyser-fixtures). In a probe world, `/scriptevent vbprobe:cases` lists the cases that the behavior pack defines.

| Case | Java action | Bedrock result |
| --- | --- | --- |
| `movement-corner-place` | Aim down 60° at the southwest corner of a single block and use dirt | The block appears on the south face. |
| `movement-wind-jump`, `movement-wind-late` | Fire straight down at takeoff or 110 ms later | The charge launches the player higher at takeoff. Both jumps end on the platform. |
| `movement-sprint-bridge` | Sprint while placing blocks, then jump | The player crosses eight or more consecutive dirt blocks without falling. |
| `movement-jump-bridge` | Hold Use and forward, then hold Jump | The player crosses eight or more consecutive dirt blocks and jumps twice without falling. |
| `movement-jump-honey`, `movement-walk-honey` | Jump or walk on honey | The jump rises 0.514 blocks. Walking speed reaches 0.05928 blocks per tick. |
| `movement-slide-honey` | Fall against a nine-block honey wall | The player slides at 0.12 blocks per tick and lands. |
| `movement-web-berry`, `movement-berry-web` | Walk along the boundary between a web and a sweet berry bush | The web limits movement to 0.0245 blocks per tick on either side. |
| `movement-sprint-jump`, `movement-low-ceiling` | Hold Jump while sprinting in the open or walking under a two-block ceiling | Jumps repeat every twelve ticks in the open and every ten ticks under the ceiling. |
| `movement-diagonal-sprint`, `movement-sprint-reset` | Sprint diagonally or release forward twice while holding Sprint | Diagonal speed reaches 0.2806 blocks per tick. Sprint restarts after each release. |
| `movement-air-knockback` | Jump forward and receive two hits seven ticks apart | Both hits reverse forward motion and lift the player above normal jump height. |
| `movement-left`, `movement-right` | Hold A or D | The player moves at least 0.6 blocks in the requested local direction. |
| `block-break`, `creative-block-break` | Break a dirt block in Survival or Creative | The block becomes air. |
| `block-place` | Place a dirt block against stone | Exactly one dirt block appears next to the stone and one dirt item remains. |
| `tnt-explosion` | Light TNT with flint and steel in Creative | The TNT is gone and at least one nearby floor block is removed. |
| `water-flow` | Empty a water bucket against stone | Water spreads into more than one block. |
| `drop-item`, `inventory-script-slot` | Drop one emerald | The inventory count decreases by one. For the scripted stack, the held and dropped emeralds must both keep their name and lore. |
| `creative-select` | Search for a nether star and place it in the hotbar | The server sees a nether star in the player inventory. |
| `creative-replace` | Replace an emerald in the first hotbar slot with a nether star | The server sees the nether star in that slot. |
| `creative-replace-main` | Replace an emerald in the first main inventory slot with a nether star | The server sees the nether star in that slot. |
| `creative-replace-twice` | Replace an emerald in the first hotbar slot with a nether star, then with ender pearls | The slot holds ender pearls, and no emerald or nether star remains. |
| `equip-helmet`, `equip-offhand`, `eat-golden-apple` | Use or swap the held item | The equipment slot or effect state changes. |
| `offhand-remove` | Open the inventory and move the offhand shield into a slot | The first main inventory slot holds one shield with its name and lore intact. The offhand and cursor are empty. |
| `offhand-close-cursor` | On Bedrock Dedicated Server, close the inventory while carrying the offhand shield on the cursor | The first hotbar slot gets one shield with its name and lore intact. The cursor and offhand are empty. |
| `entity-attack`, `entity-name` | Hit or name a cow | The cow loses health or has the expected name. |
| `map-hold` | Use an empty map | The held item becomes a filled map. The runner saves a Java screenshot for visual review. |
| `command-time`, `command-completion`, `command-denied` | Submit `/time set day`, including Tab completion | Time changes for an allowed player and stays at night for a denied player. |
| `command-execute-completion`, `command-marker-completion` | On Bedrock Dedicated Server, use Tab to complete `set` in `/execute run time set day` and `next` in `/time set day next` | Both commands change night to day. |
| `respawn`, `dimension-change` | The pack kills or moves the player | The server reports a respawn or a change to the Nether while Java remains connected. |
| `inventory-to-hotbar` | Move four emeralds from the first main inventory slot to the first hotbar slot on Bedrock Dedicated Server. | The source slot is empty and all four emeralds are in the first hotbar slot. |
| `chest-transfer` | Move emeralds from a chest into the hotbar | The chest is empty and the player has four emeralds. |
| `chest-authored-one-empty`, `chest-authored-one-merge` | Place and open the named probe chest, click an omitted slot, then activate its authored count-one slot. | Three source emeralds and both hidden diamonds remain. Exactly one emerald reaches the empty hotbar cell or merges into slot 15. |
| `chest-rapid-transfer` | Shift-click emeralds and diamonds from two chest slots in quick succession | The chest is empty and the player has four emeralds and three diamonds. |
| `chest-pickup-all` | Double-click one of three emerald stacks in a chest, then place the cursor stack | The chest is empty and the player has all nine emeralds. |
| `lab-table-then-chest` | Use a lab table, then transfer emeralds from a nearby chest | The chest opens while the lab table remains in place, and the emeralds reach the player. |
| `chest-boat-transfer`, `chest-minecart-transfer` | Open vehicle storage and shift-click emeralds | The vehicle storage is empty and the player has four emeralds. |
| `furnace-quick-move-log` | Shift-click eight oak logs into a furnace whose input holds 63 logs | The input slot holds 64 logs, the fuel slot stays empty, and the player keeps seven logs. |
| `furnace-quick-move-coal` | Shift-click eight coal into an empty furnace | All eight coal reach the fuel slot. |
| `brewing-stand` | Add nether wart to a stand with three water bottles and blaze powder, then take the potions | The player has three identical brewed potions, and the stand holds no bottles or ingredient. |
| `furnace-book-cook`, `smoker-book-cook`, `blast-furnace-book-cook` | Choose the recipe from the recipe book, then take the result | The player has one cooked beef, or one netherite scrap from the blast furnace. The input and output slots are empty. |
| `anvil-rename-stack`, `anvil-clear-name` | Use an anvil on BDS to rename four sheets of paper or clear their custom name | All four sheets return to the first hotbar slot with the requested name or no custom name. The player spends one level. |
| `anvil-repair-material` | Repair an iron sword with 100 damage using a stack of four ingots on BDS | The sword has full durability, two ingots remain, and the player spends two levels. |
| `enchant-basic` | Add an iron sword and lapis to an enchanting table and choose an enchantment | The sword is enchanted, two lapis remain, and the player's level drops below 30. |
| `offhand-ineligible-block` | Press F to swap dirt from the main hand to the offhand | Bedrock rejects offhand dirt. The offhand stays empty, the main hand keeps both dirt blocks, and no dirt is placed. |
| `offhand-shield-use` | Hold use with a shield in the offhand | Bedrock sees the sneak input that raises the shield. |
| `offhand-elytra-rocket` | Glide and right-click with offhand rockets | Glide and movement samples exist, and all three offhand rockets remain unused. |
| `mainhand-elytra-rocket` | Glide and use a mainhand rocket | A rocket is consumed during glide and horizontal speed increases. |
| `boat-forward` | Hold W in a boat on water | The ridden boat stays on the water, moves at least 0.8 blocks, and never moves two blocks in one tick. |
| `minecart-dismount` | Ride a minecart along powered rails, then press Shift | The player dismounts after the minecart travels more than two blocks and stays within three blocks of the dismount point. |
| `shield-projectile-baseline` | Stand without a shield in front of a skeleton | An arrow hits the player and causes damage. |
| `armored-zombie-render` | Spawn a slowed zombie in iron helmet, iron chestplate and diamond boots and take a Java screenshot | The zombie exists, and Bedrock reports the three armor pieces when its equipment is readable from scripts. |
| `native-actor-sweep` | Run explicitly with `--gameplay-cases native-actor-sweep` to spawn the living and summonable non-living vanilla actor types, boats, dropped items and a falling block, leave the player in survival so ranged mobs create their projectiles, and use a fishing rod, lingering potion, trident and ender pearl | Every spawned type logs a native decision on the plain and shader clients. Only the area effect cloud, which has no model, logs Java rendering. The leash knot and dragon fireball stay listed as exclusions because `native-leash-knot` and `native-dragon-fireball` capture them. |
| `native-equipment-variants` | Spawn an iron-armored saddled horse, a leather-armored horse and a decorated trader llama in a side-on row | The three fixtures stand still and take a close Java screenshot of the armor, saddle and llama decor. |
| `shield-projectile-block` | Hold the offhand shield up in front of a skeleton | An arrow hits while the shield is raised and causes no damage. |
| `crafting-manual-sticks` | Place two planks in a crafting table grid and take the output | The player has four sticks and no planks. |
| `crafting-book-sticks` | Choose the stick recipe from the recipe book and take the output | The player has four sticks and no planks. |
| `crafting-bulk-sticks` | Fill two grid cells with four planks each and shift-click the output | The player has sixteen sticks and no planks. |
| `crafting-multistack-sticks` | Split 34 planks equally between two grid cells and shift-click the output once | The player has stacks of 64 and 4 sticks and no planks. |

Visual cases also run on the native client for reference captures: `bun run test:integration -- --route bedrock-bedrock --gameplay-cases native-items,native-boats` joins the native Bedrock client and sends the cases' screenshots and input to its window. Only cases without Java-specific checks work there.

The runner saves before and after screenshots, logs, and `gameplay-results.json` under `.stackanvil/integration/runs/`. It records each failure and continues through the remaining cases while both game processes are alive. The screenshots for maps, equipment, naming, and creative selection support visual review. The block and inventory cases check server state after Java input. The entity sweeps still need packet or client state inspection to prove that a specific translated Java entity update arrived.

After the gameplay cases, the runner restarts the Java client and checks that it rejoins the same Bedrock world. It runs the modpack join even when a gameplay assertion fails, then exits with the recorded failures. The resource pack run also reconnects while it checks cache reuse.

## Real-time control

This optional case uses the plain Java client and a [local Bedrock server](development.md#run-join-integration-tests).
If your default server uses a different release, set `STACKANVIL_JAVA_BEDROCK_SERVER_HOME` to the compatible installation.

```bash
bun run lab leases
bun run test:integration -- --route java-bedrock --plain-only --gameplay-cases realtime-course
```

The [controller](capture-lab.md#control-a-private-game-from-live-frames) locates the lime wool on the screen and jumps over a red barrier.
It holds the attack button until it sees blue concrete behind the wool.
The server measures the jump height and travel distance.
It confirms that the wool is gone and the blue block remains.

The run saves screenshots and `gameplay-results.json` in a private directory under `.stackanvil/integration/runs/`.
The `feedback` field reports the frame rate, decision count, longest frame gap and longest response time.

## Complex gameplay

Run the BDS cases for ranged use, projectile combat, slowing terrain, fluids, creative flight, moving item use, and fishing:

```bash
bun run test:integration -- --route java-bedrock --gameplay-complex
```

You can combine `--gameplay-complex` with `--gameplay-probe` or select individual IDs with `--gameplay-cases`.
The Java/Geyser probe does not implement these fixtures; the runner rejects that route before starting servers.

| Case                                                                            | Java action                                                                  | Server assertion                                                                                                               |
| ------------------------------------------------------------------------------- | ---------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------ |
| `bow-release`                                                                   | Hold use, then release                                                       | Ordered start/release events, one moving owned arrow, and one consumed arrow.                                                  |
| `bow-cancel`                                                                    | Change hotbar slot while drawing                                             | Charging started, no arrow spawned, and ammunition remained unchanged.                                                         |
| `bow-no-ammo`                                                                   | Attempt to draw without arrows                                               | No projectile or ammunition change. Compare with `bow-release` to detect missing input handling.                               |
| `crossbow-load`                                                                 | Charge without firing                                                        | Start/completion events, one consumed arrow, and no projectile.                                                                |
| `crossbow-fire`                                                                 | Load, release, then use again                                                | A completed load precedes one owned arrow, with one arrow consumed in total.                                                   |
| `crossbow-retain`                                                               | Load, switch away and back, then fire                                        | Server slot samples witness the round trip between completion and the shot.                                                    |
| `splash-potion-throw`, `lingering-potion-throw`                                 | Throw the default potion                                                     | A use event, one matching owned projectile, and one consumed potion.                                                           |
| `frame-tap`, `frame-break`, `creative-frame-break` | Tap or hold attack on an empty frame | A survival tap leaves the frame intact. A hold returns one frame. A creative tap removes it without a drop. The support stays intact. |
| `frame-waterlog` | Insert a named emerald, fill and drain the frame with water, then punch it | The frame stays visible and the player recovers the named emerald exactly once. |
| `frame-retrieve`, `glow-frame-retrieve` | Insert a named emerald, tap attack on the regular frame or hold it on the glow frame, and walk forward | The frame stays in place. The player recovers one emerald with its name intact and no loose drops remain. |
| `fall-stone`, `fall-slime` | Drop ten blocks onto stone or slime | Stone causes seven damage. Slime causes no damage and bounces the player between six and seven blocks. |
| `fall-hay`, `fall-hay-high` | Drop ten or twenty blocks onto hay | The ten-block drop causes no damage. The twenty-block drop causes one damage. |
| `fall-honey` | Drop ten blocks onto honey | The player lands at the full block height, takes two damage and stays grounded. |
| `powder-snow-sink`                                                              | Remain on powder snow without boots                                          | At least ten samples in powder snow and a landing two blocks below the surface.                                                |
| `powder-snow-boots`                                                             | Remain on powder snow with leather boots                                     | Leather boots remain equipped and the player stays on the surface.                                                             |
| `water-forward`                                                                 | Hold forward while submerged                                                 | At least ten water samples and 0.6 blocks of forward travel.                                                                   |
| `creative-flight-ascend`                                                        | Toggle flight and hold jump                                                  | At least ten flight samples and ascent above one block.                                                                        |
| `bow-short-release`                                                             | Release after a short draw                                                   | One consumed arrow and an owned projectile after a draw of at most twelve server ticks.                                        |
| `bow-water-release`                                                             | Draw and release while submerged                                             | A valid shot and at least ten water samples during use.                                                                        |
| `bow-hit`, `crossbow-hit`                                                       | Fire at a stationary cow                                                     | The owned arrow hits the fixture target, causes damage, and lowers its health.                                                 |
| `crossbow-cancel`                                                               | Change slot during loading                                                   | A witnessed slot change, no completed load, no projectile, and unchanged ammunition.                                           |
| `crossbow-no-ammo`                                                              | Attempt to load without arrows                                               | No projectile or ammunition change. Compare with the positive loading case.                                                    |
| `bow-infinity`                                                                  | Draw and release an Infinity bow with arrows                                 | One owned arrow, ordered charging events, and no ammunition consumption.                                                       |
| `bow-infinity-no-ammo`                                                          | Attempt to draw an Infinity bow without arrows                               | No projectile or ammunition change.                                                                                            |
| `crossbow-multishot`                                                            | Load and fire a Multishot crossbow                                           | Three distinct owned arrows in one volley, after completion, with one arrow consumed.                                          |
| `crossbow-quick-charge-1`, `crossbow-quick-charge-2`, `crossbow-quick-charge-3` | Load and fire each Quick Charge level                                        | One consumed arrow and one owned shot, with completion inside the target BDS timing window.                                    |
| `crossbow-piercing-0`, `crossbow-piercing-1`, `crossbow-piercing-4`             | Fire one crossbow arrow through a stationary target chain                    | The same arrow damages one, two, or five targets in order. The next target remains untouched.                                  |
| `bow-knockback-release`, `crossbow-knockback-fire`                              | Charge through a scripted knockback, then release or fire                    | Airborne displacement occurs during charging, followed by one owned shot and one consumed arrow.                               |
| `bow-knockback-cancel`, `crossbow-knockback-cancel`                             | Change slot after knockback during charging                                  | Airborne displacement precedes cancellation, with no projectile and unchanged ammunition.                                      |
| `bow-server-slot-use`, `crossbow-server-slot-use`                               | Let the server select snowballs during charging, then use the selected stack | Charging cancels without spending an arrow; the new stack loses one snowball and launches one owned projectile.                |
| `splash-potion-speed`                                                           | Throw a swiftness potion downward                                            | One consumed potion, its owned impact, and a later speed effect with positive duration.                                        |
| `lingering-potion-slowness`                                                     | Throw a lingering slowness potion downward                                   | The matching impact, a nearby cloud, and a later slowness effect.                                                              |
| `fireball-hit`, `small-fireball-hit`                                            | Remain in the firing lane                                                    | A natural ghast or blaze shot hits the player and causes health loss.                                                          |
| `fireball-dodge`, `small-fireball-dodge`                                        | Move aside after launch                                                      | Player samples show sideways movement before the shot passes the original position, without contact or damage.                 |
| `fireball-reflect`                                                              | Attack after launch                                                          | The player's attack changes projectile ownership and reverses its motion without player damage.                                |
| `water-current`                                                                 | Remain idle in flowing water                                                 | At least ten flowing-water samples and downstream displacement.                                                                |
| `lava-current`                                                                  | Remain idle in flowing lava with fire resistance                             | At least 20 lava samples and a median downstream step near 0.007 blocks.                                                       |
| `lava-forward`                                                                  | Hold forward with fire resistance                                            | At least ten lava samples and forward displacement.                                                                            |
| `bubble-column-up`, `bubble-column-down`                                        | Remain idle above soul sand or magma                                         | At least ten column samples and a launch above water or a landing on magma.                                                    |
| `pearl-wind-charge`, `pearl-wind-charge-moving`                                 | Throw an ender pearl, then a wind charge, standing still or while walking    | A pearl teleport, a wind-charge launch, and a settled landing. The moving case also requires walking before the throw.         |
| `eat-moving-repeat`, `eat-moving-last`                                          | Hold use on golden apples while walking                                      | Eating completes while moving, grants absorption, and stops when the last apple is consumed.                                   |
| `fishing-early-reel`, `fishing-entity-reel`                                     | Cast a fishing rod, then reel in early or after hooking a cow                | One cast and one reel remove the hook without a reward. The cow case also requires a live pull and three points of rod damage. |

Ranged observations include event ticks, remaining use duration, ammunition counts, projectile IDs, and sampled projectile speed.
Incoming-shot observations also retain player positions and velocities after launch.
The dodge assertion rejects movement that occurs only after the projectile passes.
It rejects absent, stale, unordered, or non-finite player samples.
The Script API reports `useDuration` as remaining ticks, not elapsed charge time.
The movement cases retain up to 200 frames of position, velocity, fluid, flight, sprint and ground state. Jump intervals and total elapsed jump time allow one server tick of sampling variation.
Ranged knockback cases apply one Script API impulse four server ticks after the weapon's accepted start event.
They retain its requested force, position, and velocity before and after the call.
Their assertions require upward and horizontal displacement during charging.
A successful shot without that displacement cannot pass.
Callbacks stop when use ends, the fixture closes, or another fixture replaces it.
These cases exercise movement and item use together; they do not prove correct impulse timing or historical replay.
Fluid samples include the block type and liquid depth where available.
Projectile combat retains bounded trajectories, native collision bounds, ownership, attacks, impacts, and damage.
The start event waits for a natural shot before the Java driver begins its response.
It allows twenty seconds for a shot on a collision course.
Off-course shots are removed, and the shooter stops after the selected shot.
This isolates one incoming projectile from the blaze's random burst spread.
This collision-course check belongs to the test fixture; it does not replace production movement physics.
These server observations support diagnosis and later native comparison.
They do not prove local trajectory accuracy, complete charge or damage formulas, potion duration scaling, or correction replay.

The runner detects the drawn selection in any hotbar cell, then selects cell zero before input.
Cancellation can leave another cell selected.

Quick Charge levels 1, 2, and 3 must complete 19–21, 14–16, and 9–11 ticks after the start event.
These windows reject both an ordinary reload and an immediate completion.
Piercing targets are spaced so that one wide actor cannot take repeated contact across consecutive ticks.
Repeated contact against overlapping actors remains a separate client parity requirement.

Headless BDS controls, some through a synthetic protocol client, cover the fireball, reflection, target damage, enchantment, and potion effect assertions.
The Piercing cases also pass with Java mouse input through direct and ViaProxy connections.
For the other cases, Java input, client rendering, native comparisons, and direct or ViaProxy gameplay remain unverified.
Crossbow rockets have no fixture. The generic projectile observer cannot establish rocket ownership, and the initial actor motion does not establish a crossbow trajectory.
The [complex gameplay matrix](bedrock-complex-gameplay.md) retains the remaining combat, flight, mount, inventory, fluid, and network requirements.

## Resource pack conversion

The [resource probe](../test-packs/resource-probe/resource_pack/manifest.json) defines a custom item texture and a block with the same checkerboard pattern. Run the cache and rendering test.

```bash
bun run test:bedrock:resources
```

The server places the block before the first join. The runner checks that Java shows a pink checkerboard on the first join and after it reconnects.
The second join must reuse the cached conversion.

The runner then restarts ViaProxy with the same cache directory and a new pack version. Java must show a cyan checkerboard.
On each join, the runner also compares the converted item and block textures with the source image.

To test a custom actor on unmodified Java, run the probe with a stock Bedrock mode.

```bash
bun run test:bedrock:resources --plain-only --stock bedrock
```

On the first join, the server summons a pink cube. The runner right-clicks the cube and checks that it turns cyan. It then attacks the cube and checks that it turns pink again.

The runner also checks for a green particle burst beside the cube. It checks the converted sound and sends playback commands with the client muted. Use `--stock enhanced` to include the lightmap shader and camera fade.

The test writes a unique token into the pack for each run. This prevents a result from an earlier local run from hiding a conversion failure. The runner uses a private server and never edits the source Bedrock installation.

## Limits

The pack can change world state and read server state. It cannot manufacture an arbitrary Bedrock packet, read the Java renderer state, or prove map pixel accuracy by itself. The named entity catalog remains a diagnostic sweep. Use `/scriptevent vbprobe:all auto` in a disposable world to run it. The full sweep takes about 30 minutes and can alter terrain.

The game integration suite needs signed-in clients and a private Wayland display. Hosted CI runs the TypeScript tests and build, but it does not run account-based game joins. Keep screenshots, packet traces, credentials, and raw traffic under the ignored `.stackanvil/` directory.

## Geyser fixtures

The Geyser fixture runs Paper with Geyser and the [Java probe](../test-packs/java-probe/README.md). Geyser serves Bedrock 1.26.70 over NetherNet with its built-in HTTP signaling on loopback. Run the join, or add `--geyser-probe` for the custom entity, item, and block cases:

```bash
bun run test:integration -- --route java-geyser --reuse-build --plain-only --geyser-probe
```

The runner downloads the checksum-pinned server and plugin JARs from `integration/geyser.json`, starts Paper, and waits for Geyser's signaling endpoint. The Java client joins through ViaProxy. Geyser registers built-in custom blocks on every server, so the fixture also covers a stock Geyser join.
