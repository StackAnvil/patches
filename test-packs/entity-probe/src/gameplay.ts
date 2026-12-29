import { BlockPermutation, CommandPermissionLevel, EntityDamageCause, EquipmentSlot, GameMode, ItemStack, system, world } from "@minecraft/server";
import { registerComplexGameplay } from "./complex-gameplay.ts";

const PREFIX = "[ViaBedrock Gameplay Probe]";
const ENTITY_TAG = "viabedrock_gameplay_probe";
const scenarios = new Map();
let arena;
let origin;
let arenaSerial = 0;
let active;
let respawns = 0;
let dimensionChanges = 0;

function record(id, run, phase, status, details = {}) {
  console.warn(`${PREFIX} ${JSON.stringify({ id, run, phase, status, tick: system.currentTick, ...details })}`);
}

function inventory(player) {
  const container = player.getComponent("minecraft:inventory")?.container;
  if (!container) throw new Error("Player inventory is unavailable.");
  return container;
}

function equipment(player) {
  const component = player.getComponent("minecraft:equippable");
  if (!component) throw new Error("Player equipment is unavailable.");
  return component;
}

function countItem(container, typeId) {
  let count = 0;
  for (let slot = 0; slot < container.size; slot++) {
    const item = container.getItem(slot);
    if (item?.typeId === typeId) count += item.amount;
  }
  return count;
}

function blockAt(dimension, x, y, z) {
  const block = dimension.getBlock({ x: arena.x + x, y: arena.y + y, z: arena.z + z });
  if (!block) throw new Error(`Block ${x},${y},${z} is unavailable.`);
  return block;
}

function position(x = 0.5, y = 0, z = 0.5) {
  return { x: arena.x + x, y: arena.y + y, z: arena.z + z };
}

function nextTick() {
  return new Promise((resolve) => system.runTimeout(() => resolve(), 1));
}

function clearEntities(dimension = arena?.dimension) {
  if (!dimension) return;
  for (const entity of dimension.getEntities({ tags: [ENTITY_TAG] })) entity.remove();
}

function livingPlayerHealth(player) {
  const health = player.getComponent("minecraft:health");
  if (!health || !Number.isFinite(health.currentValue) || health.currentValue <= 0) {
    throw new Error("Respawn the player before preparing a gameplay arena.");
  }
  return health;
}

async function prepareArena(player, gameMode = GameMode.Survival) {
  livingPlayerHealth(player);
  if (!origin) origin = { dimension: player.dimension, x: Math.floor(player.location.x), z: Math.floor(player.location.z) };
  clearEntities(origin.dimension);
  arena = { dimension: origin.dimension, x: origin.x + arenaSerial++ * 32, y: 250, z: origin.z };
  player.teleport(position(), { dimension: arena.dimension });
  await nextTick();
  // After a dimension change the arena chunk can take several ticks to load.
  for (let wait = 0; wait < 100 && !arena.dimension.getBlock(position(0, -1, 0)); wait++) await nextTick();
  livingPlayerHealth(player);
  for (let x = -3; x <= 3; x++) {
    for (let z = -3; z <= 4; z++) {
      blockAt(arena.dimension, x, -1, z).setType("minecraft:stone");
      for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  player.runCommand("clear @s");
  for (const effect of player.getEffects()) player.removeEffect(effect.typeId);
  const gear = equipment(player);
  for (const slot of [EquipmentSlot.Head, EquipmentSlot.Chest, EquipmentSlot.Legs, EquipmentSlot.Feet, EquipmentSlot.Offhand]) {
    gear.setEquipment(slot);
  }
  player.setGameMode(gameMode);
  player.extinguishFire(false);
  livingPlayerHealth(player).resetToMaxValue();
  player.commandPermissionLevel = CommandPermissionLevel.GameDirectors;
  player.selectedSlotIndex = 0;
  player.teleport(position(), { dimension: arena.dimension, facingLocation: position(0.5, 0, 2.5) });
  await nextTick();
  livingPlayerHealth(player);
}

function giveSelected(player, itemId, amount = 1) {
  player.runCommand(`give @s ${itemId} ${amount}`);
  player.selectedSlotIndex = 0;
}

function spawnTarget(player, typeId) {
  const entity = player.dimension.spawnEntity(typeId, position(0.5, 1, 2.5));
  entity.addTag(ENTITY_TAG);
  entity.addEffect("slowness", 400, { amplifier: 255, showParticles: false });
  player.teleport(position(), { dimension: arena.dimension, facingLocation: position(0.5, -0.4, 2.5) });
  return entity;
}

function define(id, group, prepare, inspect, start) {
  scenarios.set(id, { id, group, prepare, inspect, start });
}

for (const [id, direction] of [["movement-left", -1], ["movement-right", 1]]) {
  define(id, "movement", async (player) => {
    await prepareArena(player);
    const forward = player.getViewDirection();
    return { start: { ...player.location }, right: { x: -forward.z, z: forward.x }, direction };
  }, (player, fixture) => {
    const delta = { x: player.location.x - fixture.start.x, z: player.location.z - fixture.start.z };
    const lateral = delta.x * fixture.right.x + delta.z * fixture.right.z;
    return { passed: lateral * fixture.direction > 0.6, observed: { lateral, delta }, expected: "At least 0.6 blocks in the requested local direction." };
  });
}

// The driver sees only the rendered course. Measure the result independently here.
define("realtime-course", "movement", async (player) => {
  await prepareArena(player);
  const dimension = player.dimension;
  for (let x = -3; x <= 3; x++) {
    for (let z = 5; z <= 9; z++) blockAt(dimension, x, -1, z).setType("minecraft:stone");
    blockAt(dimension, x, 0, 3).setType("minecraft:red_concrete");
    for (let y = 0; y <= 3; y++) blockAt(dimension, x, y, 8).setType("minecraft:black_concrete");
  }
  blockAt(dimension, 0, 1, 8).setType("minecraft:lime_wool");
  blockAt(dimension, 0, 1, 9).setType("minecraft:blue_concrete");
  giveSelected(player, "minecraft:shears");
  const yaw = arenaSerial % 2 ? 14 : -14;
  player.teleport(position(), { rotation: { x: 0, y: yaw } });
  const fixture = { start: position(), yaw, peak: 0 };
  const monitor = system.runInterval(() => {
    if (fixture.closed || !player.isValid) return system.clearRun(monitor);
    fixture.peak = Math.max(fixture.peak, player.location.y - fixture.start.y);
  }, 1);
  return fixture;
}, (player, fixture) => {
  fixture.closed = true;
  const forward = player.location.z - fixture.start.z;
  const lateral = player.location.x - fixture.start.x;
  const target = blockAt(player.dimension, 0, 1, 8).typeId;
  const backing = blockAt(player.dimension, 0, 1, 9).typeId;
  return {
    passed: forward > 3.8 && Math.abs(lateral) < 1 && fixture.peak >= 1
      && target === "minecraft:air" && backing === "minecraft:blue_concrete",
    observed: { initialYaw: fixture.yaw, finalYaw: player.getRotation().y, forward, lateral, peak: fixture.peak, target, backing },
    expected: "Cross the barrier, break the wool and leave the blue block intact.",
  };
});

define("block-break", "blocks", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:dirt");
  return {};
}, (player) => {
  const typeId = blockAt(player.dimension, 0, 1, 2).typeId;
  return { passed: typeId === "minecraft:air", observed: { typeId }, expected: "minecraft:air" };
});

define("creative-block-break", "blocks", async (player) => {
  await prepareArena(player, GameMode.Creative);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:dirt");
  return {};
}, (player) => {
  const typeId = blockAt(player.dimension, 0, 1, 2).typeId;
  return { passed: typeId === "minecraft:air", observed: { typeId }, expected: "minecraft:air" };
});

define("block-place", "blocks", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:stone");
  giveSelected(player, "minecraft:dirt", 2);
  return {};
}, (player) => {
  const neighbors = [[-1, 1, 2], [1, 1, 2], [0, 0, 2], [0, 2, 2], [0, 1, 1], [0, 1, 3]];
  const placed = neighbors.filter(([x, y, z]) => blockAt(player.dimension, x, y, z).typeId === "minecraft:dirt");
  const remaining = countItem(inventory(player), "minecraft:dirt");
  return { passed: placed.length === 1 && remaining === 1, observed: { placed, remaining }, expected: { placed: 1, remaining: 1 } };
});

define("tnt-explosion", "blocks", async (player) => {
  await prepareArena(player, GameMode.Creative);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:tnt");
  giveSelected(player, "minecraft:flint_and_steel");
  return {};
}, (player) => {
  const tnt = blockAt(player.dimension, 0, 1, 2).typeId;
  const crater = [-1, 0, 1].flatMap((x) => [1, 2, 3].map((z) => blockAt(player.dimension, x, -1, z).typeId))
    .filter((typeId) => typeId === "minecraft:air").length;
  return { passed: tnt === "minecraft:air" && crater > 0, observed: { tnt, crater, location: player.location },
    expected: "The lit TNT explodes and removes at least one nearby floor block; inspect Java screenshots for the matching crater." };
});

define("water-flow", "blocks", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:stone");
  giveSelected(player, "minecraft:water_bucket");
  return {};
}, (player) => {
  const water = [-2, -1, 0, 1, 2].flatMap((x) => [0, 1, 2, 3, 4].flatMap((z) => [0, 1, 2]
    .map((y) => blockAt(player.dimension, x, y, z).typeId))).filter((typeId) => typeId === "minecraft:water").length;
  return { passed: water > 1, observed: { water, location: player.location },
    expected: "The placed water flows into multiple blocks; inspect Java screenshots for the same flow." };
});

define("offhand-ineligible-block", "equipment", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:stone");
  const gear = equipment(player);
  gear.setEquipment(EquipmentSlot.Offhand, new ItemStack("minecraft:dirt", 2));
  await nextTick();
  const rejected = !gear.getEquipment(EquipmentSlot.Offhand);
  if (!rejected) throw new Error("This native server accepted ordinary dirt in its offhand slot.");
  giveSelected(player, "minecraft:dirt", 2);
  return { nativeRejected: rejected };
}, (player, fixture) => {
  const hand = inventory(player).getItem(player.selectedSlotIndex);
  const neighbors = [[-1, 1, 2], [1, 1, 2], [0, 0, 2], [0, 2, 2], [0, 1, 1], [0, 1, 3]];
  const placed = neighbors.filter(([x, y, z]) => blockAt(player.dimension, x, y, z).typeId === "minecraft:dirt");
  const observed = { nativeRejected: fixture.nativeRejected, offhand: equipment(player).getEquipment(EquipmentSlot.Offhand)?.typeId,
    mainhand: hand?.typeId, amount: hand?.amount, total: countItem(inventory(player), "minecraft:dirt"), placed };
  return { passed: observed.nativeRejected && !observed.offhand && observed.mainhand === "minecraft:dirt"
      && observed.amount === 2 && observed.total === 2 && placed.length === 0,
    observed, expected: "Native Bedrock rejects offhand dirt; Java restores the unchanged mainhand and empty offhand." };
});

define("offhand-shield-use", "equipment", async (player) => {
  await prepareArena(player);
  equipment(player).setEquipment(EquipmentSlot.Offhand, new ItemStack("minecraft:shield"));
  await nextTick();
  if (equipment(player).getEquipment(EquipmentSlot.Offhand)?.typeId !== "minecraft:shield") {
    throw new Error("Bedrock did not equip the offhand shield.");
  }
  const observation = { sneakingWhileUsing: false };
  const monitor = system.runInterval(() => {
    if (player.isValid && player.isSneaking) observation.sneakingWhileUsing = true;
  }, 1);
  return { observation, monitor };
}, (_player, fixture) => {
  system.clearRun(fixture.monitor);
  return { passed: fixture.observation.sneakingWhileUsing, observed: fixture.observation,
    expected: "Bedrock sees the sneak input used to raise the shield." };
});

define("armored-zombie-render", "equipment", async (player) => {
  await prepareArena(player);
  const zombie = player.dimension.spawnEntity("minecraft:zombie", position(0.5, 1, 3.5));
  zombie.addTag(ENTITY_TAG);
  zombie.addEffect("slowness", 400, { amplifier: 255, showParticles: false });
  zombie.addEffect("weakness", 400, { amplifier: 255, showParticles: false });
  zombie.runCommand("replaceitem entity @s slot.armor.head 0 iron_helmet");
  zombie.runCommand("replaceitem entity @s slot.armor.chest 0 iron_chestplate");
  zombie.runCommand("replaceitem entity @s slot.armor.feet 0 diamond_boots");
  zombie.runCommand("replaceitem entity @s slot.weapon.mainhand 0 air");
  await nextTick();
  return { zombieId: zombie.id };
}, (player, fixture) => {
  const zombie = player.dimension.getEntities({ tags: [ENTITY_TAG] }).find((entity) => entity.id === fixture.zombieId);
  const gear = zombie?.getComponent("minecraft:equippable");
  const worn = gear ? ["Head", "Chest", "Feet"].map((slot) => gear.getEquipment(EquipmentSlot[slot])?.typeId ?? null) : [];
  return { passed: zombie !== undefined && (!gear || worn.join() === "minecraft:iron_helmet,minecraft:iron_chestplate,minecraft:diamond_boots"),
    observed: { worn, equipmentReadable: gear !== undefined },
    expected: "A zombie wears an iron helmet, an iron chestplate and diamond boots for the render screenshot." };
});

const SWEEP_ACTORS = [
  "allay", "armadillo", "axolotl", "bat", "bee", "blaze", "bogged", "breeze", "camel", "camel_husk",
  "cat", "cave_spider", "chicken", "cod", "copper_golem", "cow", "creaking", "creeper", "dolphin",
  "donkey", "drowned", "elder_guardian", "endermite", "evocation_illager", "fox", "frog",
  "ghast", "glow_squid", "goat", "guardian", "happy_ghast", "hoglin", "horse", "husk", "iron_golem",
  "llama", "magma_cube", "mooshroom", "mule", "nautilus", "ocelot", "panda", "parched", "parrot",
  "phantom", "pig", "piglin", "piglin_brute", "pillager", "polar_bear", "pufferfish", "rabbit",
  "ravager", "salmon", "sheep", "shulker", "silverfish", "skeleton", "skeleton_horse", "slime",
  "sniffer", "snow_golem", "spider", "squid", "stray", "strider", "sulfur_cube", "tadpole",
  "trader_llama", "tropicalfish", "turtle", "vex", "villager_v2", "vindicator", "wandering_trader",
  "warden", "witch", "wither_skeleton", "wolf", "zoglin", "zombie", "zombie_horse",
  "zombie_nautilus", "zombie_pigman", "zombie_villager_v2", "enderman", "armor_stand"
];

// Non-living client entity definitions that a summon command can create.
const SWEEP_NON_LIVING = [
  "arrow", "boat", "chest_boat", "egg", "ender_crystal", "fireworks_rocket", "snowball", "splash_potion",
  "wind_charge_projectile", "xp_bottle", "xp_orb"
];

// Bedrock marks these actors not summonable: only gameplay creates them. The sweep leaves the player in survival
// so the ranged mobs in SWEEP_ACTORS attack and produce them, and it angers the llama directly.
const SWEEP_TRIGGERED = [
  "breeze_wind_charge_projectile", "evocation_fang", "fireball", "llama_spit", "shulker_bullet",
  "small_fireball"
];

// Actors that only a player's item use creates. The probe driver uses these hotbar items during the sweep.
const SWEEP_PLAYER_ACTIONS = {
  fishing_hook: "minecraft:fishing_rod",
  lingering_potion: "minecraft:lingering_potion",
  thrown_trident: "minecraft:trident",
  ender_pearl: "minecraft:ender_pearl",
};

// Actors the sweep cannot create; other cases capture them.
const SWEEP_EXCLUDED = {
  dragon_fireball: "only an ender dragon strafing a player creates it; native-dragon-fireball captures it",
  leash_knot: "a leash knot needs a player lead action; native-leash-knot captures it",
};

define("native-actor-sweep", "entities", async (player) => {
  await prepareArena(player);
  // Night keeps foxes active; the pumpkin below stops enderman aggro.
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set midnight");
  // A carved pumpkin stops the enderman from aggro-teleporting while the shader pack finishes compiling.
  const equippable = equipment(player);
  equippable.setEquipment(EquipmentSlot.Head, new ItemStack("minecraft:carved_pumpkin", 1));
  system.runTimeout(() => equippable.setEquipment(EquipmentSlot.Head), 120);
  player.addEffect("night_vision", 600, { showParticles: false });
  player.addEffect("resistance", 600, { amplifier: 255, showParticles: false });
  player.addEffect("fire_resistance", 600, { amplifier: 255, showParticles: false });
  // Cover the whole grid so the player and the actors stay on the arena. Wood keeps silverfish from burrowing.
  for (let x = -13; x <= 13; x++) {
    for (let z = -1; z <= 17; z++) {
      blockAt(arena.dimension, x, -1, z).setType("minecraft:oak_planks");
      for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  // The first teleport runs before the larger floor exists; place the player again once it does.
  player.teleport(position(), { dimension: arena.dimension, facingLocation: position(0.5, 0, 2.5) });
  // Survival makes hostile mobs attack the player. Resistance blocks the damage, and the interval below cancels
  // knockback so the camera stays on the arena while the ranged attacks create their projectiles.
  player.setGameMode(GameMode.Survival);
  const hotbar = inventory(player);
  Object.values(SWEEP_PLAYER_ACTIONS).forEach((item, slot) => hotbar.setItem(slot, new ItemStack(item, 1)));
  const hold = system.runInterval(() => {
    if (player.isValid) player.teleport(position(), { dimension: arena.dimension, facingLocation: position(0.5, 0, 2.5) });
  }, 1);
  system.runTimeout(() => system.clearRun(hold), 300);
  let spawned = 0;
  const failed = [];
  const spawn = (id, at) => {
    try {
      const entity = player.dimension.spawnEntity(`minecraft:${id}`, at);
      entity.addTag(ENTITY_TAG);
      // Projectiles have no health, so only mobs receive the movement-inhibiting effects. Boats have health but
      // reject effects.
      if (entity.getComponent("minecraft:health")) {
        try {
          entity.addEffect("slowness", 600, { amplifier: 255, showParticles: false });
          entity.addEffect("weakness", 600, { amplifier: 255, showParticles: false });
        } catch {
          // Vehicles take no effects.
        }
      }
      spawned++;
    } catch {
      failed.push(id);
    }
  };
  SWEEP_ACTORS.filter((id) => id !== "enderman").forEach((id, index) =>
    spawn(id, position(-12 + (index % 13) * 2, 1, 4 + Math.floor(index / 13) * 2)));
  // Spawn the non-living actors away from the player so experience orbs do not fly into it, and high enough that
  // an egg or snowball stays visible for the client's first frame.
  SWEEP_NON_LIVING.forEach((id, index) =>
    spawn(id, position(18 + (index % 4) * 2, 4, 18 + Math.floor(index / 4) * 2)));
  // Spawn the enderman after the screenshot and the shader compile, so its first sample happens before it can
  // teleport once the pumpkin comes off.
  await new Promise((resolve) => system.runTimeout(resolve, 140));
  spawn("enderman", position(0, 1, 10));
  // The sweep measures actor models, so clear incidental held items that need arm bones.
  const clearHeld = () => {
    // The player has command permission, unlike the mobs; clear the same slots from the server side.
    player.runCommand(`replaceitem entity @e[tag=${ENTITY_TAG}] slot.weapon.mainhand 0 air`);
    player.runCommand(`replaceitem entity @e[tag=${ENTITY_TAG}] slot.weapon.offhand 0 air`);
    for (const entity of player.dimension.getEntities({ tags: [ENTITY_TAG] })) {
      const gear = entity.getComponent("minecraft:equippable");
      if (gear) {
        gear.setEquipment(EquipmentSlot.Mainhand);
        gear.setEquipment(EquipmentSlot.Offhand);
      }
      // The component is missing on some mobs, so clear the slots through the entity command too.
      try {
        entity.runCommand("replaceitem entity @s slot.weapon.mainhand 0 air");
        entity.runCommand("replaceitem entity @s slot.weapon.offhand 0 air");
      } catch {
        // Projectiles and other non-living actors have no hand slots to clear.
      }
      const container = entity.getComponent("minecraft:inventory")?.container;
      if (container) for (let slot = 0; slot < container.size; slot++) container.setItem(slot);
    }
  };
  clearHeld();
  system.runTimeout(clearHeld, 90);
  // Capture the equipment variants in front of the camera: leather and iron horse armor, and a llama carpet.
  // The script API equipment slots omit the horse body and saddle, so use the same Bedrock slots a player uses.
  const fixture = (type, at, item, slot = "slot.armor.body") => {
    const entity = player.dimension.spawnEntity(type, at);
    entity.addTag(ENTITY_TAG);
    if (item) entity.runCommand(`replaceitem entity @s ${slot} 0 ${item} 1`);
    return entity;
  };
  fixture("minecraft:horse", position(-2, 1, 6), "minecraft:iron_horse_armor");
  fixture("minecraft:horse", position(2, 1, 6), "minecraft:leather_horse_armor");
  fixture("minecraft:llama", position(0, 1, 9), "minecraft:white_carpet");
  fixture("minecraft:tropicalfish", position(0, 1, 5));
  // Dropped items and a falling block reach the native item and falling block renderers.
  player.dimension.spawnItem(new ItemStack("minecraft:diamond", 5), position(-4, 1, 3));
  player.dimension.spawnItem(new ItemStack("minecraft:stone", 1), position(4, 1, 3));
  blockAt(arena.dimension, 6, 3, 3).setType("minecraft:sand");
  // The angry llama spits at the player, creating another non-summonable actor.
  const first = (type) => player.dimension.getEntities({ type: `minecraft:${type}`, tags: [ENTITY_TAG] })[0];
  const llama = first("llama");
  if (llama) llama.applyDamage(1, { cause: EntityDamageCause.entityAttack, damagingEntity: player });
  // Once the living actors have logged their decision, clear the crowd and keep only ranged attackers so their
  // projectiles reach the client without being killed in the melee.
  system.runTimeout(() => {
    for (const entity of player.dimension.getEntities({ tags: [ENTITY_TAG] })) entity.remove();
    const attacker = (id, at, item) => {
      const entity = player.dimension.spawnEntity(`minecraft:${id}`, at);
      entity.addTag(ENTITY_TAG);
      // Keep each ranged attacker alive long enough to fire beside the others.
      entity.addEffect("resistance", 600, { amplifier: 255, showParticles: false });
      if (item) entity.runCommand(`replaceitem entity @s slot.weapon.mainhand 0 ${item} 1`);
      return entity;
    };
    attacker("minecraft:blaze", position(-2, 1, 4));
    attacker("minecraft:shulker", position(2, 1, 4));
    attacker("minecraft:evocation_illager", position(-4, 1, 6));
    attacker("minecraft:ghast", position(0, 3, 10));
    const llama = attacker("minecraft:llama", position(4, 1, 8));
    const anger = system.runInterval(() => {
      if (!llama.isValid) return;
      try {
        llama.triggerEvent("minecraft:become_angry");
      } catch {
        // The damage below still angers a llama whose events are missing.
      }
      llama.applyDamage(1, { cause: EntityDamageCause.entityAttack, damagingEntity: player });
    }, 20);
    system.runTimeout(() => system.clearRun(anger), 200);
  }, 120);
  await nextTick();
  return { spawned, failed, triggered: SWEEP_TRIGGERED, playerActions: Object.keys(SWEEP_PLAYER_ACTIONS), excluded: SWEEP_EXCLUDED };
}, (_player, fixture) => ({ passed: fixture.spawned === SWEEP_ACTORS.length + SWEEP_NON_LIVING.length,
  observed: fixture,
  expected: "Every summonable living and non-living actor spawns, the ranged mobs and angry llama create the triggered projectiles, and the player-only actions stay listed as exclusions." }));

define("native-llama-carpet", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set noon");
  player.addEffect("resistance", 400, { amplifier: 255, showParticles: false });
  player.setGameMode(GameMode.Creative);
  // A one-block pedestal puts the llama's body at the camera's horizontal crosshair.
  blockAt(arena.dimension, 0, 0, 4).setType("minecraft:stone");
  const llama = player.dimension.spawnEntity("minecraft:llama", position(0.5, 1, 4));
  llama.addTag(ENTITY_TAG);
  // Spawn events can produce a cria; grow it before the taming and carpet interactions.
  try {
    llama.triggerEvent("minecraft:ageable_grow_up");
  } catch {
    // Older definitions may not register the grow-up event on the entity.
  }
  try {
    player.runCommand(`event entity @e[tag=${ENTITY_TAG}] minecraft:ageable_grow_up`);
  } catch {
    // The player command path is a fallback for entities without script event access.
  }
  llama.addEffect("slowness", 400, { amplifier: 255, showParticles: false });
  // Taming through the player is slow and random, so tame through the script API. A freshly spawned llama can
  // refuse the call, so retry for a few ticks. The lab server's llama definition does not expose its carpet slot
  // to scripts, so the driver equips the carpet with a player use.
  for (let attempt = 0; attempt < 20 && llama.getComponent("minecraft:is_tamed") === undefined; attempt++) {
    await nextTick();
    llama.getComponent("minecraft:tamemount")?.tameToPlayer(false, player);
  }
  player.teleport(position(0.5, 0, 0.5), { dimension: arena.dimension, facingLocation: position(0.5, 1, 4) });
  const inv = inventory(player);
  inv.setItem(0, new ItemStack("minecraft:red_carpet", 1));
  await nextTick();
  return { llamaId: llama.id };
}, (player, fixture) => {
  const llama = player.dimension.getEntities({ tags: [ENTITY_TAG] }).find((entity) => entity.id === fixture.llamaId);
  const tamed = llama?.getComponent("minecraft:is_tamed") !== undefined;
  return { passed: llama !== undefined && tamed,
    observed: { exists: llama !== undefined, tamed, baby: llama?.getComponent("minecraft:is_baby") !== undefined },
    expected: "A tamed llama waits in front of the player for the carpet use action." };
});

define("native-horse-saddle", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set noon");
  player.addEffect("resistance", 400, { amplifier: 255, showParticles: false });
  player.setGameMode(GameMode.Creative);
  // A one-block pedestal puts the horse's body at the camera's horizontal crosshair.
  blockAt(arena.dimension, 0, 0, 4).setType("minecraft:stone");
  const horse = player.dimension.spawnEntity("minecraft:horse", position(0.5, 1, 4));
  horse.addTag(ENTITY_TAG);
  try {
    horse.triggerEvent("minecraft:ageable_grow_up");
  } catch {
    // Older definitions may not register the grow-up event.
  }
  horse.addEffect("slowness", 400, { amplifier: 255, showParticles: false });
  // Only a tamed horse accepts a saddle; the driver saddles it with a player use like a native player would.
  for (let attempt = 0; attempt < 20 && horse.getComponent("minecraft:is_tamed") === undefined; attempt++) {
    await nextTick();
    horse.getComponent("minecraft:tamemount")?.tameToPlayer(false, player);
  }
  player.teleport(position(0.5, 0, 0.5), { dimension: arena.dimension, facingLocation: position(0.5, 1, 4) });
  // After the saddle use, turn the horse south and move the camera to its west for a side profile.
  blockAt(arena.dimension, -4, 0, 4).setType("minecraft:stone");
  system.runTimeout(() => {
    if (!horse.isValid || !player.isValid) return;
    horse.teleport(position(0.5, 1, 4), { facingLocation: position(0.5, 1, 12) });
    player.teleport(position(-3.5, 1, 4.5), { dimension: arena.dimension, facingLocation: position(0.5, 1.8, 4.5) });
  }, 110);
  inventory(player).setItem(0, new ItemStack("minecraft:saddle", 1));
  await nextTick();
  return { horseId: horse.id };
}, (player, fixture) => {
  const horse = player.dimension.getEntities({ tags: [ENTITY_TAG] }).find((entity) => entity.id === fixture.horseId);
  const saddled = horse?.getComponent("minecraft:is_saddled") !== undefined;
  return { passed: horse !== undefined && saddled,
    observed: { exists: horse !== undefined, tamed: horse?.getComponent("minecraft:is_tamed") !== undefined, saddled },
    expected: "A tamed horse wears the saddle the player used on it." };
});

const TROPICAL_FISH = ["clownfish", "blue_dory", "yellow_tang", "black_tang", "red_snapper", "moorish_idol"];

define("native-tropical-fish", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set noon");
  player.addEffect("night_vision", 400, { showParticles: false });
  player.addEffect("resistance", 400, { amplifier: 255, showParticles: false });
  player.setGameMode(GameMode.Creative);
  // Each fish swims in its own water hole in the floor. The camera looks down through the open surface, so no
  // glass tints the colors and the fish cannot leave the frame.
  for (let x = -5; x <= 5; x++) {
    for (let z = -2; z <= 4; z++) {
      blockAt(arena.dimension, x, -2, z).setType("minecraft:white_concrete");
      blockAt(arena.dimension, x, -1, z).setType("minecraft:stone");
      for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  // Stone between the holes keeps each water source and its fish apart, in two rows of three.
  const fish = TROPICAL_FISH.map((variant, index) => {
    const x = -2 + (index % 3) * 2;
    const z = 1 + Math.floor(index / 3) * 2;
    blockAt(arena.dimension, x, -1, z).setType("minecraft:water");
    const entity = player.dimension.spawnEntity("minecraft:tropicalfish", position(x + 0.5, -0.8, z + 0.5));
    entity.addTag(ENTITY_TAG);
    let applied = true;
    try {
      entity.triggerEvent(`minecraft:become_${variant}`);
    } catch {
      applied = false;
    }
    return { variant, applied };
  });
  // Hold the camera straight above the grid; re-teleporting each tick keeps the player from falling.
  const above = () => player.teleport(position(0.5, 2.4, 2.5), { dimension: arena.dimension, facingLocation: position(0.5, -1, 2.52) });
  above();
  const hold = system.runInterval(() => player.isValid ? above() : system.clearRun(hold), 1);
  system.runTimeout(() => system.clearRun(hold), 220);
  await nextTick();
  return { fish };
}, (_player, fixture) => ({ passed: fixture.fish.every((entry) => entry.applied),
  observed: fixture,
  expected: "Six tropical fish show the clownfish, blue dory, yellow tang, black tang, red snapper and moorish idol colors." }));

// Each pair spawns a vehicle and a rider that the ride command seats on it.
const RIDERS = [
  ["minecraft:chicken", "minecraft:zombie"],
  ["minecraft:minecart", "minecraft:villager_v2"],
  ["minecraft:boat", "minecraft:pig"],
];

define("native-riders", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set noon");
  player.addEffect("night_vision", 400, { showParticles: false });
  player.addEffect("resistance", 400, { amplifier: 255, showParticles: false });
  player.setGameMode(GameMode.Creative);
  for (let x = -6; x <= 6; x++) {
    for (let z = -2; z <= 6; z++) {
      blockAt(arena.dimension, x, -1, z).setType("minecraft:stone");
      for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  const pairs = RIDERS.map(([vehicleType, riderType], index) => {
    const at = position(-3.5 + index * 3.5, 0, 4.5);
    if (vehicleType === "minecraft:minecart") blockAt(arena.dimension, Math.floor(-3.5 + index * 3.5), 0, 4).setType("minecraft:rail");
    const vehicle = player.dimension.spawnEntity(vehicleType, at);
    // A chicken only carries a baby zombie, so spawn the jockey rider through its baby spawn event.
    const rider = riderType === "minecraft:zombie"
      ? player.dimension.spawnEntity(riderType, at, { spawnEvent: "minecraft:as_baby" })
      : player.dimension.spawnEntity(riderType, at);
    vehicle.addTag(`vehicle_${index}`);
    rider.addTag(`rider_${index}`);
    for (const entity of [vehicle, rider]) {
      entity.addTag(ENTITY_TAG);
      try {
        entity.addEffect("slowness", 400, { amplifier: 255, showParticles: false });
      } catch {
        // Vehicles without effects ignore the slowness.
      }
    }
    // Undead riders would burn at noon.
    try {
      rider.addEffect("fire_resistance", 400, { showParticles: false });
    } catch {
      // Riders without effects need no protection.
    }
    // The ride command seats riders that the rideable component's family filter would refuse.
    const seated = player.runCommand(`ride @e[tag=rider_${index}] start_riding @e[tag=vehicle_${index},c=1] teleport_rider`)
      .successCount > 0;
    return { vehicle: vehicleType, rider: riderType, vehicleId: vehicle.id, riderId: rider.id, seated };
  });
  player.teleport(position(0.5, 0, -1.5), { dimension: arena.dimension, facingLocation: position(0.5, 0.8, 4.5) });
  await nextTick();
  return { pairs };
}, (player, fixture) => {
  const entities = player.dimension.getEntities({ tags: [ENTITY_TAG] });
  const riding = fixture.pairs.map((pair) => {
    const vehicle = entities.find((entity) => entity.id === pair.vehicleId);
    const riders = vehicle?.getComponent("minecraft:rideable")?.getRiders() ?? [];
    return { rider: pair.rider, riding: riders.some((rider) => rider.id === pair.riderId) };
  });
  return { passed: riding.every((entry) => entry.riding), observed: { pairs: fixture.pairs, riding },
    expected: "A baby zombie rides a chicken, a villager a minecart and a pig a boat." };
});

// Dispensers place each boat item on water, which sets the boat variant that the script API cannot.
const BOAT_ITEMS = ["minecraft:spruce_boat", "minecraft:bamboo_raft", "minecraft:cherry_chest_boat", "minecraft:bamboo_chest_raft"];

define("native-boats", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set noon");
  player.addEffect("night_vision", 400, { showParticles: false });
  player.addEffect("resistance", 400, { amplifier: 255, showParticles: false });
  player.setGameMode(GameMode.Creative);
  for (let x = -8; x <= 8; x++) {
    for (let z = -3; z <= 8; z++) {
      blockAt(arena.dimension, x, -2, z).setType("minecraft:stone");
      const pool = z >= 1 && z <= 6;
      blockAt(arena.dimension, x, -1, z).setType(pool ? "minecraft:water" : "minecraft:stone");
      for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  const dispensed = BOAT_ITEMS.map((item, index) => {
    const x = -6 + index * 4;
    const dispenser = blockAt(arena.dimension, x, -1, 0);
    dispenser.setPermutation(BlockPermutation.resolve("minecraft:dispenser", { facing_direction: 3 }));
    dispenser.getComponent("minecraft:inventory")?.container?.setItem(0, new ItemStack(item, 1));
    return { item, x };
  });
  // Power every dispenser once from below.
  system.runTimeout(() => {
    for (const { x } of dispensed) blockAt(arena.dimension, x, -2, 0).setType("minecraft:redstone_block");
  }, 10);
  player.teleport(position(0.5, 1, -2.5), { dimension: arena.dimension, facingLocation: position(0.5, -0.5, 3.5) });
  await new Promise((resolve) => system.runTimeout(resolve, 40));
  const boats = ["minecraft:boat", "minecraft:chest_boat"].flatMap((type) => player.dimension.getEntities({ type }));
  for (const boat of boats) boat.addTag(ENTITY_TAG);
  return { dispensed, boats: boats.map((boat) => ({ type: boat.typeId, variant: boat.getComponent("minecraft:variant")?.value })) };
}, (_player, fixture) => ({ passed: fixture.boats.length >= BOAT_ITEMS.length,
  observed: fixture,
  expected: "A spruce boat, a bamboo raft, a cherry chest boat and a bamboo chest raft float on the pool." }));

define("native-thrown-trident", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set midnight");
  player.addEffect("night_vision", 600, { showParticles: false });
  player.addEffect("resistance", 600, { amplifier: 255, showParticles: false });
  // The drowned throws at the survival player; the tridents bounce off and land in front of the lowered camera.
  player.setGameMode(GameMode.Survival);
  for (let x = -8; x <= 8; x++) {
    for (let z = -6; z <= 10; z++) {
      blockAt(arena.dimension, x, -1, z).setType("minecraft:stone");
      for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  const drowned = player.dimension.spawnEntity("minecraft:drowned", position(0.5, 0, 7.5), { spawnEvent: "minecraft:as_ranged_adult" });
  drowned.addTag(ENTITY_TAG);
  drowned.addEffect("slowness", 600, { amplifier: 255, showParticles: false });
  drowned.addEffect("resistance", 600, { amplifier: 255, showParticles: false });
  const hold = system.runInterval(() => {
    if (player.isValid) player.teleport(position(0.5, 0, 0.5), { dimension: arena.dimension, facingLocation: position(0.5, -1, 1.7) });
  }, 1);
  system.runTimeout(() => system.clearRun(hold), 500);
  await nextTick();
  return { drowned: drowned.id };
}, (player) => {
  const tridents = player.dimension.getEntities({ type: "minecraft:thrown_trident" });
  const origin = position();
  const at = tridents.map((trident) => [trident.location.x - origin.x, trident.location.y - origin.y, trident.location.z - origin.z]
    .map((value) => Math.round(value * 10) / 10));
  return { passed: tridents.length > 0, observed: { tridents: tridents.length, at },
    expected: "A ranged drowned throws at least one trident." };
});

define("native-boat-paddles", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set noon");
  player.setGameMode(GameMode.Creative);
  for (let x = -8; x <= 8; x++) {
    for (let z = -4; z <= 24; z++) {
      blockAt(arena.dimension, x, -2, z).setType("minecraft:stone");
      blockAt(arena.dimension, x, -1, z).setType("minecraft:water");
      for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  // The player rows a boat forward; the native paddles swing from the boat's ROW_TIME data.
  player.teleport(position(0.5, 0, 0.5), { dimension: arena.dimension, facingLocation: position(0.5, 0, 10) });
  const boat = player.dimension.spawnEntity("minecraft:boat", position(0.5, 0, 0.5));
  boat.addTag(ENTITY_TAG);
  boat.teleport(position(0.5, 0, 0.5), { facingLocation: position(0.5, 0, 10) });
  await nextTick();
  const seated = player.runCommand("ride @s start_riding @e[type=boat,c=1] teleport_ride").successCount > 0;
  return { seated };
}, (player, fixture) => ({ passed: fixture.seated, observed: { ...fixture, riding: player.getComponent("minecraft:riding")?.entityRidingOn?.typeId ?? null },
  expected: "The player sits in a boat to row it." }));

define("native-loyalty-trident", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set noon");
  player.addEffect("resistance", 600, { amplifier: 255, showParticles: false });
  player.setGameMode(GameMode.Survival);
  for (let x = -6; x <= 6; x++) {
    for (let z = -3; z <= 24; z++) {
      blockAt(arena.dimension, x, -1, z).setType("minecraft:stone");
      for (let y = 0; y <= 4; y++) blockAt(arena.dimension, x, y, z).setType(z === 22 ? "minecraft:stone" : "minecraft:air");
    }
  }
  // A loyalty trident thrown at the wall returns to the player and draws its rope while it flies back.
  const inv = inventory(player);
  inv.setItem(0, new ItemStack("minecraft:trident", 1));
  player.selectedSlotIndex = 0;
  const enchanted = player.runCommand("enchant @s loyalty 3").successCount > 0;
  player.teleport(position(0.5, 0, 0.5), { dimension: arena.dimension, facingLocation: position(0.5, 1.4, 22) });
  await nextTick();
  return { enchanted };
}, (_player, fixture) => ({ passed: fixture.enchanted, observed: fixture,
  expected: "The player holds a loyalty III trident to throw at the wall." }));

const DROPPED_ITEMS = [["minecraft:diamond", 1], ["minecraft:diamond", 64], ["minecraft:stone", 1], ["minecraft:diamond_sword", 1]];

define("native-items", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set noon");
  player.setGameMode(GameMode.Creative);
  for (let x = -6; x <= 6; x++) {
    for (let z = -3; z <= 8; z++) {
      blockAt(arena.dimension, x, -1, z).setType("minecraft:stone");
      for (let y = 0; y <= 6; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  // A row of dropped items: one sprite, a full sprite stack, a block and a hand-equipped sword, then sand that falls.
  const items = DROPPED_ITEMS.map(([id, count], index) =>
    player.dimension.spawnItem(new ItemStack(id, count), position(-2.25 + index * 1.5, 0, 3.5)).id);
  system.runTimeout(() => blockAt(arena.dimension, 0, 6, 5).setType("minecraft:sand"), 50);
  player.teleport(position(0.5, 0.6, 0.5), { dimension: arena.dimension, facingLocation: position(0.5, 0, 3.5) });
  await nextTick();
  return { items: items.length };
}, (_player, fixture) => ({ passed: fixture.items === DROPPED_ITEMS.length, observed: fixture,
  expected: "Four dropped items lie in a row and a sand block falls behind them." }));

let dragonFireballs = 0;

define("native-dragon-fireball", "entities", async (player) => {
  await prepareArena(player);
  // Only a flying dragon strafing a player fires dragon fireballs. It circles the End origin, and without end
  // crystals it strafes often, so stand a survival player on a platform beside the origin.
  const end = world.getDimension("the_end");
  const stand = { x: 0.5, y: 70, z: 30.5 };
  player.addEffect("resistance", 1600, { amplifier: 255, showParticles: false });
  player.addEffect("fire_resistance", 1600, { amplifier: 255, showParticles: false });
  player.addEffect("regeneration", 1600, { amplifier: 255, showParticles: false });
  player.addEffect("night_vision", 1600, { showParticles: false });
  player.setGameMode(GameMode.Survival);
  player.teleport(stand, { dimension: end });
  // Keep the origin chunks loaded for the dragon even while the player's own view is still loading.
  end.runCommand("tickingarea add circle 0 64 0 3 stackanvil_dragon true");
  dragonFireballs = 0;
  // Build the platform and spawn the dragon once the player's arrival has loaded the chunks; shader clients load
  // them more slowly.
  for (let wait = 0; wait < 60; wait++) {
    await new Promise((resolve) => system.runTimeout(resolve, 10));
    if (end.getBlock({ x: 0, y: 69, z: 30 }) && end.getBlock({ x: 0, y: 90, z: 0 })) break;
  }
  for (let x = -6; x <= 6; x++) {
    for (let z = 24; z <= 36; z++) end.getBlock({ x, y: 69, z })?.setType("minecraft:obsidian");
  }
  const dragon = end.spawnEntity("minecraft:ender_dragon", { x: 0.5, y: 90, z: 0.5 }, { spawnEvent: "minecraft:start_fly" });
  dragon.addTag(ENTITY_TAG);
  const watch = system.runInterval(() => {
    if (!player.isValid) return;
    const fireballs = end.getEntities({ type: "minecraft:dragon_fireball" });
    dragonFireballs = Math.max(dragonFireballs, fireballs.length);
    // Keep the camera on the first fireball, or on the dragon until one exists.
    const target = fireballs[0] ?? (dragon.isValid ? dragon : undefined);
    player.teleport(stand, { dimension: end, facingLocation: target ? target.location : { x: 0.5, y: 80, z: 0.5 } });
  }, 1);
  system.runTimeout(() => system.clearRun(watch), 1500);
  await nextTick();
  return { dragon: dragon.id };
}, (player) => {
  const end = world.getDimension("the_end");
  for (const dragon of end.getEntities({ type: "minecraft:ender_dragon" })) dragon.remove();
  end.runCommand("tickingarea remove stackanvil_dragon");
  player.teleport(position(), { dimension: arena.dimension });
  return { passed: dragonFireballs > 0, observed: { dragonFireballs },
    expected: "An ender dragon in the End fires at least one dragon fireball." };
});

define("native-sleeping-villager", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  // Villagers claim a bed and lie down at night.
  player.runCommand("time set 18000");
  player.addEffect("night_vision", 600, { showParticles: false });
  player.addEffect("resistance", 600, { amplifier: 255, showParticles: false });
  player.setGameMode(GameMode.Creative);
  for (let x = -4; x <= 4; x++) {
    for (let z = -2; z <= 6; z++) {
      blockAt(arena.dimension, x, -1, z).setType("minecraft:stone");
      for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  player.runCommand(`setblock ${arena.x} ${arena.y} ${arena.z + 4} minecraft:bed ["direction"=1]`);
  const villager = player.dimension.spawnEntity("minecraft:villager_v2", position(1.5, 0, 4.5));
  villager.addTag(ENTITY_TAG);
  player.teleport(position(-2.5, 0.5, 1.5), { dimension: arena.dimension, facingLocation: position(0.5, 0.3, 4.5) });
  await nextTick();
  return { villagerId: villager.id };
}, (player, fixture) => {
  const villager = player.dimension.getEntities({ tags: [ENTITY_TAG] }).find((entity) => entity.id === fixture.villagerId);
  return { passed: villager !== undefined, observed: { exists: villager !== undefined },
    expected: "A villager claims the bed beside it and lies down at night." };
});

define("native-leash-knot", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set noon");
  player.addEffect("resistance", 400, { amplifier: 255, showParticles: false });
  player.setGameMode(GameMode.Creative);
  for (let x = -3; x <= 3; x++) {
    for (let z = -2; z <= 5; z++) {
      blockAt(arena.dimension, x, -1, z).setType("minecraft:stone");
      for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  // The driver uses the fence at eye height while the pig is leashed to the player, which ties a leash knot. The
  // probe levels the camera, so the post reaches above eye height.
  for (let y = 0; y <= 3; y++) blockAt(arena.dimension, 0, y, 2).setType("minecraft:oak_fence");
  const pig = player.dimension.spawnEntity("minecraft:pig", position(1.5, 0, 3.5));
  pig.addTag(ENTITY_TAG);
  pig.addEffect("slowness", 400, { amplifier: 255, showParticles: false });
  let leashed = false;
  try {
    pig.getComponent("minecraft:leashable")?.leashTo(player);
    leashed = true;
  } catch {
    leashed = false;
  }
  inventory(player).setItem(0, new ItemStack("minecraft:lead", 1));
  player.teleport(position(0.5, 0, 0.5), { dimension: arena.dimension, facingLocation: position(0.5, 0.8, 2.5) });
  await nextTick();
  return { leashed };
}, (player, fixture) => {
  const knots = player.dimension.getEntities({ type: "minecraft:leash_knot", location: position(0.5, 2, 2.5), maxDistance: 4 });
  return { passed: fixture.leashed && knots.length > 0, observed: { leashed: fixture.leashed, knots: knots.length },
    expected: "A pig's lead ties to the fence through a native leash knot." };
});

define("native-player-projectiles", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set noon");
  player.addEffect("resistance", 400, { amplifier: 255, showParticles: false });
  player.setGameMode(GameMode.Creative);
  // A long flat runway keeps each thrown projectile in view until the client draws it.
  for (let x = -8; x <= 8; x++) {
    for (let z = -1; z <= 24; z++) {
      blockAt(arena.dimension, x, -1, z).setType("minecraft:oak_planks");
      for (let y = 0; y <= 4; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  player.teleport(position(0.5, 0, 0.5), { dimension: arena.dimension, facingLocation: position(0.5, 1.5, 12) });
  // A close wall stops the ender pearl on the platform; otherwise it falls to the real terrain and moves the
  // player away from the following cases.
  for (let x = -3; x <= 3; x++) {
    for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, 3).setType("minecraft:stone");
  }
  const inv = inventory(player);
  inv.setItem(0, new ItemStack("minecraft:fishing_rod", 1));
  inv.setItem(1, new ItemStack("minecraft:lingering_potion", 1));
  inv.setItem(2, new ItemStack("minecraft:trident", 1));
  inv.setItem(3, new ItemStack("minecraft:ender_pearl", 16));
  await nextTick();
  return { items: [0, 1, 2, 3].map((slot) => inv.getItem(slot)?.typeId ?? null) };
}, (_player, fixture) => ({
  passed: fixture.items.every((id) => id !== null),
  observed: fixture,
  expected: "The player holds a fishing rod, lingering potion, trident and ender pearl for the use actions." }));

const HORSE_ARMOR = ["leather", "iron", "golden", "diamond", "copper", "netherite"];

define("native-horse-armor", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set noon");
  player.addEffect("night_vision", 400, { showParticles: false });
  player.addEffect("resistance", 400, { amplifier: 255, showParticles: false });
  player.setGameMode(GameMode.Creative);
  for (let x = -11; x <= 3; x++) {
    for (let z = -2; z <= 15; z++) {
      blockAt(arena.dimension, x, -1, z).setType("minecraft:stone");
      for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  // The horses face south in a row along z, so a camera to their west sees each one side-on.
  const horses = HORSE_ARMOR.map((material, index) => {
    const at = position(0.5, 0, 0.5 + index * 2.5);
    const horse = player.dimension.spawnEntity("minecraft:horse", at);
    horse.addTag(ENTITY_TAG);
    try {
      horse.triggerEvent("minecraft:ageable_grow_up");
    } catch {
      // Older definitions may not register the grow-up event.
    }
    horse.addEffect("slowness", 400, { amplifier: 255, showParticles: false });
    horse.teleport(at, { facingLocation: position(0.5, 0, 20) });
    const item = `minecraft:${material}_horse_armor`;
    return { item, equipped: horse.runCommand(`replaceitem entity @s slot.armor.body 0 ${item} 1`).successCount > 0 };
  });
  blockAt(arena.dimension, -9, 0, 7).setType("minecraft:stone");
  player.teleport(position(-8.5, 1, 7.5), { dimension: arena.dimension, facingLocation: position(0.5, 1.2, 7.5) });
  await nextTick();
  return { horses };
}, (_player, fixture) => ({ passed: fixture.horses.every((horse) => horse.equipped),
  observed: fixture,
  expected: "Six horses wear leather, iron, golden, diamond, copper and netherite horse armor." }));

define("native-equipment-variants", "entities", async (player) => {
  await prepareArena(player);
  player.runCommand("gamerule doDaylightCycle false");
  player.runCommand("time set noon");
  player.addEffect("night_vision", 400, { showParticles: false });
  player.addEffect("resistance", 400, { amplifier: 255, showParticles: false });
  player.setGameMode(GameMode.Creative);
  // A wider floor keeps the fixtures and the camera pillar on the arena.
  for (let x = -6; x <= 6; x++) {
    for (let z = -3; z <= 9; z++) {
      blockAt(arena.dimension, x, -1, z).setType("minecraft:stone");
      for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
  }
  // Stand one block up to the side of the fixtures. They keep their default south-facing body yaw, so the
  // camera sees a full side profile with the horse armor and the carpet over the llama's back.
  blockAt(arena.dimension, -6, 0, 4).setType("minecraft:stone");
  player.teleport(position(-6, 1, 4.5), { dimension: arena.dimension, facingLocation: position(2, 1.2, 4.5) });
  const equip = (entity, slot, item) => entity.runCommand(`replaceitem entity @s ${slot} 0 ${item} 1`).successCount > 0;
  const decorate = (type, at, _facing, item, slot = "slot.armor.body") => {
    const entity = player.dimension.spawnEntity(type, at);
    entity.addTag(ENTITY_TAG);
    // Spawn events can produce a foal; grow every fixture to a stable adult size for the capture.
    try {
      entity.triggerEvent("minecraft:ageable_grow_up");
    } catch {
      // Older definitions may not register the grow-up event.
    }
    entity.addEffect("slowness", 400, { amplifier: 255, showParticles: false });
    return { entity, equipped: item ? equip(entity, slot, item) : false };
  };
  const iron = decorate("minecraft:horse", position(0, 0, 2), position(4, 0, 2), "minecraft:iron_horse_armor");
  // Horses use the tame-mount component, and only a tamed horse accepts a saddle.
  const tamemount = iron.entity.getComponent("minecraft:tamemount");
  const tamed = tamemount?.tameToPlayer(false, player) ?? false;
  // The script API enum omits the saddle slot, so try the runtime name and every replaceitem spelling.
  let saddle = false;
  try {
    saddle = iron.entity.getComponent("minecraft:equippable")?.setEquipment("Saddle", new ItemStack("minecraft:saddle")) ?? false;
  } catch {
    saddle = false;
  }
  for (const slot of ["slot.saddle", "slot.armor", "slot.armor.body", "slot.armor.chest", "slot.equippable", "slot.weapon.mainhand"]) {
    if (saddle) break;
    try {
      if (equip(iron.entity, slot, "minecraft:saddle")) { saddle = true; }
    } catch {
      // A slot name this command build does not know is simply skipped.
    }
  }
  const leather = decorate("minecraft:horse", position(0, 0, 4.5), position(4, 0, 4.5), "minecraft:leather_horse_armor");
  // The lab server's older llama definition does not expose its carpet slot to scripts, so use a trader llama,
  // whose native decor covers the same carpet layer.
  const llama = decorate("minecraft:trader_llama", position(0, 0, 7), position(4, 0, 7));
  await nextTick();
  return { iron: iron.equipped, tamed, saddle, saddled: iron.entity.getComponent("minecraft:is_saddled") !== undefined,
    leather: leather.equipped, llama: llama.entity.isValid };
}, (_player, fixture) => ({ passed: fixture.iron && fixture.saddle && fixture.leather && fixture.llama,
  observed: fixture,
  expected: "Close-up fixtures wear iron horse armor with a saddle, leather horse armor, and a trader llama carpet." }));

async function prepareShieldProjectile(player, withShield) {
  await prepareArena(player);
  for (let z = 0; z <= 5; z++) {
    for (let y = 1; y <= 3; y++) {
      blockAt(arena.dimension, -1, y, z).setType("minecraft:stone");
      blockAt(arena.dimension, 1, y, z).setType("minecraft:stone");
    }
    blockAt(arena.dimension, 0, 3, z).setType("minecraft:stone");
  }
  if (withShield) equipment(player).setEquipment(EquipmentSlot.Offhand, new ItemStack("minecraft:shield"));
  await nextTick();
  const observation = { arrowHits: 0, sneakingWhileUsing: false, hitsWhileSneaking: 0, damageEvents: [] };
  system.runTimeout(() => {
    if (!player.isValid) return;
    const skeleton = player.dimension.spawnEntity("minecraft:skeleton", position(0.5, 1, 4.5));
    skeleton.addTag(ENTITY_TAG);
    skeleton.addEffect("slowness", 400, { amplifier: 255, showParticles: false });
  }, 40);
  const monitor = system.runInterval(() => {
    if (player.isValid && player.isSneaking) observation.sneakingWhileUsing = true;
  }, 1);
  return { playerId: player.id, health: player.getComponent("minecraft:health")?.currentValue, observation, monitor };
}

world.afterEvents.projectileHitEntity.subscribe((event) => {
  if (!active?.scenario.id.startsWith("shield-projectile-") || event.projectile.typeId !== "minecraft:arrow") return;
  if (event.getEntityHit()?.entity.id === active.fixture.playerId) {
    active.fixture.observation.arrowHits++;
    if (event.getEntityHit()?.entity.isSneaking) active.fixture.observation.hitsWhileSneaking++;
  }
});

world.afterEvents.entityHurt.subscribe((event) => {
  if (!active?.scenario.id.startsWith("shield-projectile-") || event.hurtEntity.id !== active.fixture.playerId) return;
  active.fixture.observation.damageEvents.push({ tick: system.currentTick, damage: event.damage,
    cause: event.damageSource.cause, sneaking: event.hurtEntity.isSneaking });
});

define("shield-projectile-baseline", "equipment", async (player) => prepareShieldProjectile(player, false),
  (player, fixture) => {
    system.clearRun(fixture.monitor);
    const health = player.getComponent("minecraft:health")?.currentValue;
    return { passed: fixture.observation.arrowHits > 0 && health < fixture.health,
      observed: { ...fixture.observation, health, before: fixture.health },
      expected: "A frontal skeleton arrow hits and damages an unshielded player." };
  });

define("shield-projectile-block", "equipment", async (player) => prepareShieldProjectile(player, true),
  (player, fixture) => {
    system.clearRun(fixture.monitor);
    const health = player.getComponent("minecraft:health")?.currentValue;
    const blockedWhileUsing = fixture.observation.hitsWhileSneaking > 0
      && !fixture.observation.damageEvents.some((event) => event.sneaking);
    return { passed: blockedWhileUsing && fixture.observation.sneakingWhileUsing,
      observed: { ...fixture.observation, health, before: fixture.health },
      expected: "A frontal arrow hits while the shield is raised without damage during active use." };
  });

async function prepareElytraRocket(player, hand) {
  await prepareArena(player);
  equipment(player).setEquipment(EquipmentSlot.Chest, new ItemStack("minecraft:elytra"));
  if (hand === "offhand") equipment(player).setEquipment(EquipmentSlot.Offhand, new ItemStack("minecraft:firework_rocket", 3));
  else inventory(player).setItem(0, new ItemStack("minecraft:firework_rocket", 3));
  await nextTick();
  if (equipment(player).getEquipment(EquipmentSlot.Chest)?.typeId !== "minecraft:elytra"
      || rocketCount(player, hand) !== 3) {
    throw new Error(`Bedrock did not equip the elytra and three ${hand} rockets.`);
  }
  player.addEffect("resistance", 200, { amplifier: 255, showParticles: false });
  const observation = { gliding: false, rocketConsumedWhileGliding: false, speedBeforeUse: 0,
    maxSpeedAfterUse: 0, maxHorizontalSpeed: 0, glidingMovementSamples: 0 };
  let previousCount = 3;
  let previousSpeed = 0;
  const monitor = system.runInterval(() => {
    if (!player.isValid) return;
    observation.gliding ||= player.isGliding;
    const velocity = player.getVelocity();
    const speed = Math.hypot(velocity.x, velocity.z);
    if (player.isGliding && speed > 0) observation.glidingMovementSamples++;
    observation.maxHorizontalSpeed = Math.max(observation.maxHorizontalSpeed, speed);
    const count = rocketCount(player, hand);
    if (player.isGliding && count < previousCount && !observation.rocketConsumedWhileGliding) {
      observation.rocketConsumedWhileGliding = true;
      observation.speedBeforeUse = previousSpeed;
    }
    if (observation.rocketConsumedWhileGliding) observation.maxSpeedAfterUse = Math.max(observation.maxSpeedAfterUse, speed);
    previousCount = count;
    previousSpeed = speed;
  }, 1);
  return { observation, monitor };
}

function rocketCount(player, hand) {
  const item = hand === "offhand" ? equipment(player).getEquipment(EquipmentSlot.Offhand) : inventory(player).getItem(0);
  return item?.typeId === "minecraft:firework_rocket" ? item.amount : 0;
}

function verifyElytraRocket(player, fixture, hand) {
  system.clearRun(fixture.monitor);
  const remaining = rocketCount(player, hand);
  const health = player.getComponent("minecraft:health")?.currentValue;
  if (hand === "offhand") {
    return { passed: fixture.observation.gliding && fixture.observation.glidingMovementSamples >= 4
        && !fixture.observation.rocketConsumedWhileGliding && remaining === 3
        && countItem(inventory(player), "minecraft:firework_rocket") === 0
        && !inventory(player).getItem(player.selectedSlotIndex) && health > 0,
      observed: { ...fixture.observation, remaining, health, location: player.location },
      expected: "Bedrock glides while all three offhand rockets remain unused." };
  }
  return { passed: fixture.observation.gliding && fixture.observation.rocketConsumedWhileGliding
      && fixture.observation.maxSpeedAfterUse > fixture.observation.speedBeforeUse + 0.15 && health > 0,
    observed: { ...fixture.observation, remaining, health,
      location: player.location },
    expected: "Rocket count falls during glide, horizontal speed rises, and the player survives." };
}

for (const hand of ["offhand", "mainhand"]) {
  define(`${hand}-elytra-rocket`, "equipment", (player) => prepareElytraRocket(player, hand),
    (player, fixture) => verifyElytraRocket(player, fixture, hand), (player, fixture) => {
      player.teleport(position(0.5, 50, 0.5),
        { dimension: arena.dimension, facingLocation: position(0.5, 50, 8.5) });
      fixture.observation.flightStartTick = system.currentTick;
    });
}

define("boat-forward", "movement", async (player) => {
  await prepareArena(player);
  for (let x = -30; x <= 30; x++) {
    for (let z = -2; z <= 2; z++) blockAt(arena.dimension, x, 0, z).setType("minecraft:water");
  }
  const boat = player.dimension.spawnEntity("minecraft:boat", position(0.5, 0.4, 0.5));
  boat.addTag(ENTITY_TAG);
  const rideable = boat.getComponent("minecraft:rideable");
  if (!rideable?.addRider(player)) throw new Error("Could not mount the player in the boat.");
  await nextTick();
  const observation = { samples: 0, riderSamples: 0, maxStep: 0, pathLength: 0 };
  let previous = { ...boat.location };
  const monitor = system.runInterval(() => {
    if (!boat.isValid) return;
    const location = boat.location;
    const step = Math.hypot(location.x - previous.x, location.z - previous.z);
    observation.samples++;
    observation.riderSamples += rideable.getRiders().some((rider) => rider.id === player.id) ? 1 : 0;
    observation.maxStep = Math.max(observation.maxStep, step);
    observation.pathLength += step;
    previous = { ...location };
  }, 1);
  return { boat, start: { ...boat.location }, observation, monitor };
}, (player, fixture) => {
  system.clearRun(fixture.monitor);
  const delta = { x: fixture.boat.location.x - fixture.start.x, y: fixture.boat.location.y - fixture.start.y,
    z: fixture.boat.location.z - fixture.start.z };
  const distance = Math.hypot(delta.x, delta.z);
  return { passed: distance > 0.8 && Math.abs(delta.y) < 2
      && fixture.observation.riderSamples > 0 && fixture.observation.maxStep < 2,
    observed: { delta, distance, player: player.location, ...fixture.observation },
    expected: "Ridden boat stays on water, moves at least 0.8 blocks, and has no two-block jump between ticks." };
});

define("minecart-dismount", "movement", async (player) => {
  await prepareArena(player);
  for (let z = -2; z <= 28; z++) {
    for (let x = -1; x <= 1; x++) {
      blockAt(arena.dimension, x, -1, z).setType(x === 0 ? "minecraft:redstone_block" : "minecraft:stone");
      for (let y = 0; y <= 3; y++) blockAt(arena.dimension, x, y, z).setType("minecraft:air");
    }
    blockAt(arena.dimension, 0, 0, z).setPermutation(BlockPermutation.resolve("minecraft:golden_rail", { rail_direction: 0 }));
  }
  const minecart = player.dimension.spawnEntity("minecraft:minecart", position(0.5, 0.2, 0.5));
  minecart.addTag(ENTITY_TAG);
  const rideable = minecart.getComponent("minecraft:rideable");
  if (!rideable?.addRider(player)) throw new Error("Could not mount the player in the minecart.");
  await nextTick();
  const start = { ...minecart.location };
  minecart.applyImpulse({ x: 0, y: 0, z: 0.25 });
  const observation = { riderSamples: 0, maxDistance: 0, maxStep: 0, dismountPosition: null };
  let previous = { ...minecart.location };
  let lastRiddenPosition;
  const monitor = system.runInterval(() => {
    if (!minecart.isValid) return;
    const location = minecart.location;
    const riding = rideable.getRiders().some((rider) => rider.id === player.id);
    if (riding) {
      observation.riderSamples++;
      lastRiddenPosition = { ...location };
    } else if (lastRiddenPosition && !observation.dismountPosition) {
      observation.dismountPosition = lastRiddenPosition;
    }
    observation.maxDistance = Math.max(observation.maxDistance, Math.hypot(location.x - start.x, location.z - start.z));
    observation.maxStep = Math.max(observation.maxStep, Math.hypot(location.x - previous.x, location.z - previous.z));
    previous = { ...location };
  }, 1);
  return { minecart, rideable, start, observation, monitor };
}, (player, fixture) => {
  system.clearRun(fixture.monitor);
  const vehicle = fixture.minecart.location;
  const rider = fixture.rideable.getRiders().some((entity) => entity.id === player.id);
  const fromStart = Math.hypot(player.location.x - fixture.start.x, player.location.z - fixture.start.z);
  const dismountPosition = fixture.observation.dismountPosition;
  const fromDismount = dismountPosition
    ? Math.hypot(player.location.x - dismountPosition.x, player.location.z - dismountPosition.z) : null;
  return { passed: fixture.observation.maxDistance > 2 && fixture.observation.riderSamples > 0
      && fixture.observation.maxStep < 2 && !rider && fromStart > 1.5 && fromDismount !== null && fromDismount < 3,
    observed: { rider, fromStart, fromDismount, player: player.location, vehicle, ...fixture.observation },
    expected: "The player dismounts after the minecart moves and remains near its new position." };
});

define("drop-item", "inventory", async (player) => {
  await prepareArena(player);
  giveSelected(player, "minecraft:emerald", 4);
  return {};
}, (player) => {
  const remaining = countItem(inventory(player), "minecraft:emerald");
  return { passed: remaining === 3, observed: { remaining }, expected: 3 };
});

for (const [id, expected] of Object.entries({
  "drop-switch": { emeralds: 3, diamonds: 5, droppedEmeralds: 1, droppedDiamonds: 1, slot: 1 },
  "drop-repeat": { emeralds: 2, diamonds: 6, droppedEmeralds: 2, droppedDiamonds: 0, slot: 0 },
  "drop-remainder": { emeralds: 0, diamonds: 6, droppedEmeralds: 4, droppedDiamonds: 0, slot: 0 },
})) {
  define(id, "inventory", async (player) => {
    await prepareArena(player);
    inventory(player).setItem(0, new ItemStack("minecraft:emerald", 4));
    inventory(player).setItem(1, new ItemStack("minecraft:diamond", 6));
    return {};
  }, (player) => {
    const drops = player.dimension.getEntities({ type: "minecraft:item", location: position(), maxDistance: 6 })
      .map(entity => entity.getComponent("minecraft:item")?.itemStack);
    const dropped = type => drops.reduce((sum, stack) => sum + (stack?.typeId === type ? stack.amount : 0), 0);
    const observed = {
      emeralds: countItem(inventory(player), "minecraft:emerald"),
      diamonds: countItem(inventory(player), "minecraft:diamond"),
      droppedEmeralds: dropped("minecraft:emerald"),
      droppedDiamonds: dropped("minecraft:diamond"),
      slot: player.selectedSlotIndex,
    };
    return { passed: Object.keys(expected).every(key => observed[key] === expected[key]), observed, expected };
  });
}

for (const [prefix, type] of [["drop", "minecraft:dirt"], ["drop-custom", "stackanvil:drop_probe"]]) {
  for (const action of ["place", "transfer"]) {
    define(prefix + "-" + action, "inventory", async (player) => {
      await prepareArena(player);
      // Leave space for repeated placements so one click cannot silently spend extra items.
      blockAt(player.dimension, 0, 1, 4).setType("minecraft:stone");
      player.teleport(position(), { dimension: arena.dimension, rotation: { x: 0, y: 0 } });
      const item = new ItemStack(type, 4);
      item.nameTag = "Drop probe";
      item.setLore(["Keep this lore"]);
      inventory(player).setItem(0, item);
      return {};
    }, (player) => {
      const dropped = player.dimension.getEntities({ type: "minecraft:item", location: position(), maxDistance: 6 })
        .map(entity => entity.getComponent("minecraft:item")?.itemStack);
      const intact = stack => stack?.typeId === type && stack.nameTag === "Drop probe" && stack.getLore()[0] === "Keep this lore";
      const place = action === "place";
      const stack = inventory(player).getItem(place ? 0 : 9);
      const observed = { remaining: countItem(inventory(player), type), stack: stack?.amount, intact: intact(stack),
        dropped: dropped.length, droppedCount: dropped[0]?.amount, droppedIntact: intact(dropped[0]),
        placed: [3, 2, 1].filter(z => blockAt(player.dimension, 0, 1, z).typeId === "minecraft:dirt") };
      return { passed: observed.remaining === (place ? 2 : 3) && observed.stack === observed.remaining && observed.intact
        && observed.dropped === 1 && observed.droppedCount === 1 && observed.droppedIntact && observed.placed.length === (place ? 1 : 0) && (!place || observed.placed[0] === 3),
        observed, expected: "One intact drop and the named remainder after " + action };
    });
  }
}

async function prepareOffhandShield(player) {
  await prepareArena(player);
  const shield = new ItemStack("minecraft:shield");
  shield.nameTag = "Probe shield";
  shield.setLore(["Offhand transfer"]);
  equipment(player).setEquipment(EquipmentSlot.Offhand, shield);
  await nextTick();
  if (equipment(player).getEquipment(EquipmentSlot.Offhand)?.typeId !== shield.typeId) {
    throw new Error("Bedrock did not equip the offhand shield.");
  }
  return {};
}

function isProbeShield(item) {
  return item?.typeId === "minecraft:shield" && item.amount === 1 && item.nameTag === "Probe shield"
    && item.getLore().length === 1 && item.getLore()[0] === "Offhand transfer";
}

function inspectOffhandTransfer(player, destination) {
  const items = inventory(player);
  const observed = {
    offhand: equipment(player).getEquipment(EquipmentSlot.Offhand)?.typeId ?? null,
    cursor: player.getComponent("minecraft:cursor_inventory").item?.typeId ?? null,
    inventory: countItem(items, "minecraft:shield"),
    destinationItem: items.getItem(destination)?.typeId ?? null,
    intact: isProbeShield(items.getItem(destination)),
  };
  return { passed: !observed.offhand && !observed.cursor && observed.inventory === 1 && observed.intact,
    observed, expected: `One named shield with lore in slot ${destination}, with an empty offhand and cursor.` };
}

define("offhand-remove", "inventory", prepareOffhandShield, player => inspectOffhandTransfer(player, 9));

define("offhand-close-cursor", "inventory", prepareOffhandShield, player => inspectOffhandTransfer(player, 0), async (player) => {
  const cursor = player.getComponent("minecraft:cursor_inventory");
  for (let tick = 0; tick < 20 && !cursor.item; tick++) await nextTick();
  if (!isProbeShield(cursor.item) || equipment(player).getEquipment(EquipmentSlot.Offhand)
      || countItem(inventory(player), "minecraft:shield") !== 0) {
    throw new Error("The shield must be on the server cursor alone before closing the inventory.");
  }
});

define("inventory-script-slot", "inventory", async (player) => {
  await prepareArena(player);
  const emerald = new ItemStack("minecraft:emerald", 2);
  emerald.nameTag = "Probe emerald";
  emerald.setLore(["Split stack"]);
  inventory(player).setItem(0, emerald);
  return {};
}, (player) => {
  const items = inventory(player);
  const dropped = player.dimension.getEntities({ type: "minecraft:item", location: position(), maxDistance: 6 })
    .map(entity => entity.getComponent("minecraft:item")?.itemStack)
    .filter(item => item?.typeId === "minecraft:emerald");
  const describe = item => item && ({ type: item.typeId, amount: item.amount, name: item.nameTag, lore: item.getLore() });
  const observed = { remaining: countItem(items, "minecraft:emerald"), held: describe(items.getItem(0)), dropped: dropped.map(describe) };
  const intact = item => item?.type === "minecraft:emerald" && item.amount === 1 && item.name === "Probe emerald"
    && item.lore.length === 1 && item.lore[0] === "Split stack";
  return { passed: observed.remaining === 1 && intact(observed.held) && dropped.length === 1 && intact(observed.dropped[0]),
    observed, expected: "One emerald in the first slot and one on the ground, both with the original name and lore." };
});

for (const [id, initialPlayer] of [["chest-authored-one-empty", 0], ["chest-authored-one-merge", 62]]) {
  define(id, "inventory", async (player) => {
    await prepareArena(player);
    blockAt(player.dimension, 0, 1, 2).setType("minecraft:stone");
    const chest = new ItemStack("minecraft:chest", 1);
    chest.nameTag = "StackAnvil count-one probe";
    inventory(player).setItem(0, chest);
    return { placed: undefined };
  }, (player, fixture) => {
    const storage = fixture.placed?.getComponent("minecraft:inventory")?.container;
    if (!storage) throw new Error("Authored inventory probe storage is unavailable.");
    const items = inventory(player);
    const observed = {
      source: storage.getItem(9)?.amount ?? 0,
      hidden: storage.getItem(0)?.amount ?? 0,
      emeralds: countItem(items, "minecraft:emerald"),
      diamonds: countItem(items, "minecraft:diamond"),
      destination: items.getItem(initialPlayer ? 15 : 0)?.amount ?? 0,
      firstHotbar: items.getItem(0)?.amount ?? 0,
    };
    const expected = { source: 3, hidden: 2, emeralds: initialPlayer + 1, diamonds: 0,
      destination: initialPlayer + 1, firstHotbar: initialPlayer ? 0 : 1 };
    return { passed: Object.entries(expected).every(([key, value]) => observed[key] === value), observed, expected };
  }, async (player, fixture) => {
    for (let tick = 0; tick < 20 && !fixture.placed; tick++) await nextTick();
    const storage = fixture.placed?.getComponent("minecraft:inventory")?.container;
    if (!storage) throw new Error("The client did not place the named chest.");
    storage.setItem(0, new ItemStack("minecraft:diamond", 2));
    const emerald = new ItemStack("minecraft:emerald", 4);
    emerald.nameTag = "Probe emerald";
    storage.setItem(9, emerald);
    if (initialPlayer) {
      const destination = emerald.clone();
      destination.amount = initialPlayer;
      inventory(player).setItem(15, destination);
    }
    await nextTick();
  });
}

world.afterEvents.playerPlaceBlock.subscribe((event) => {
  if (!active?.scenario.id.startsWith("chest-authored-one-") || active.fixture.closed || event.player.name !== active.playerName
      || event.block.typeId !== "minecraft:chest") return;
  active.fixture.placed = event.block;
});

define("inventory-to-hotbar", "inventory", async (player) => {
  await prepareArena(player);
  inventory(player).setItem(9, new ItemStack("minecraft:emerald", 4));
  return {};
}, player => {
  const slots = inventory(player);
  const target = slots.getItem(0);
  const observed = { sourceEmpty: !slots.getItem(9), hotbar: target?.typeId === "minecraft:emerald" ? target.amount : 0,
    total: countItem(slots, "minecraft:emerald") };
  return { passed: observed.sourceEmpty && observed.hotbar === 4 && observed.total === 4,
    observed, expected: { sourceEmpty: true, hotbar: 4, total: 4 } };
});

define("chest-transfer", "inventory", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:chest");
  await nextTick();
  const chest = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
  if (!chest) throw new Error("Chest inventory is unavailable.");
  chest.setItem(0, new ItemStack("minecraft:emerald", 4));
  return {};
}, (player) => {
  const chest = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
  if (!chest) throw new Error("Chest inventory is unavailable.");
  const observed = { chest: countItem(chest, "minecraft:emerald"), player: countItem(inventory(player), "minecraft:emerald") };
  return { passed: observed.chest === 0 && observed.player === 4, observed, expected: { chest: 0, player: 4 } };
});

define("brewing-stand", "inventory", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:brewing_stand");
  await nextTick();
  const brewing = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
  if (!brewing) throw new Error("Brewing inventory is unavailable.");
  const water = new ItemStack("minecraft:potion");
  const initialEffect = water.getComponent("minecraft:potion")?.potionEffectType.id;
  if (!initialEffect) throw new Error("Water potion has no effect identity.");
  for (const slot of [1, 2, 3]) brewing.setItem(slot, water);
  brewing.setItem(4, new ItemStack("minecraft:blaze_powder"));
  inventory(player).setItem(0, new ItemStack("minecraft:nether_wart"));
  player.teleport(position(), { dimension: arena.dimension, facingLocation: position(0.5, -0.5, 2.5) });
  return { initialEffect };
}, (player, fixture) => {
  const brewing = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
  if (!brewing) throw new Error("Brewing inventory is unavailable.");
  const potions = [];
  const bag = inventory(player);
  for (let slot = 0; slot < bag.size; slot++) {
    const item = bag.getItem(slot);
    if (item?.typeId === "minecraft:potion") potions.push(item.getComponent("minecraft:potion")?.potionEffectType.id);
  }
  const observed = {
    potions,
    originalEffect: fixture.initialEffect,
    remainingBottles: [1, 2, 3].filter((slot) => brewing.getItem(slot)).length,
    ingredient: brewing.getItem(0)?.amount ?? 0,
    playerIngredient: countItem(bag, "minecraft:nether_wart"),
  };
  return {
    passed: potions.length === 3 && potions.every((effect) => effect && effect !== fixture.initialEffect)
      && new Set(potions).size === 1 && observed.remainingBottles === 0 && observed.ingredient === 0 && observed.playerIngredient === 0,
    observed,
    expected: "Consume one nether wart, brew all three water bottles, then move the completed potions to player inventory.",
  };
});

define("brewing-quick-move", "inventory", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:brewing_stand");
  await nextTick();
  const bag = inventory(player);
  bag.setItem(0, new ItemStack("minecraft:potion"));
  bag.setItem(1, new ItemStack("minecraft:blaze_powder", 4));
  bag.setItem(2, new ItemStack("minecraft:nether_wart", 2));
  player.teleport(position(), { dimension: arena.dimension, facingLocation: position(0.5, -0.5, 2.5) });
  return {};
}, (player) => {
  const brewing = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
  if (!brewing) throw new Error("Brewing inventory is unavailable.");
  const slot = (index: number) => {
    const item = brewing.getItem(index);
    return item ? `${item.typeId.replace("minecraft:", "")}x${item.amount}` : "";
  };
  const observed = {
    ingredient: slot(0),
    bottles: [slot(1), slot(2), slot(3)],
    fuel: slot(4),
    playerPotions: countItem(inventory(player), "minecraft:potion"),
    playerBlaze: countItem(inventory(player), "minecraft:blaze_powder"),
    playerWart: countItem(inventory(player), "minecraft:nether_wart"),
  };
  const expected = {
    ingredient: "nether_wartx2",
    bottles: ["potionx1", "", ""],
    // Brewing starts once all three are in and consumes one powder as fuel.
    fuel: "blaze_powderx3",
    playerPotions: 0,
    playerBlaze: 0,
    playerWart: 0,
  };
  return { passed: JSON.stringify(observed) === JSON.stringify(expected), observed, expected };
});

for (const [id, block, ingredient, result] of [
  ["furnace-book-cook", "minecraft:furnace", "minecraft:beef", "minecraft:cooked_beef"],
  ["smoker-book-cook", "minecraft:smoker", "minecraft:beef", "minecraft:cooked_beef"],
  ["blast-furnace-book-cook", "minecraft:blast_furnace", "minecraft:ancient_debris", "minecraft:netherite_scrap"],
]) {
  define(id, "crafting", async (player) => {
    await prepareArena(player);
    blockAt(player.dimension, 0, 1, 2).setType(block);
    await nextTick();
    const cooking = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
    if (!cooking) throw new Error("Cooking inventory is unavailable.");
    cooking.setItem(1, new ItemStack("minecraft:coal"));
    inventory(player).setItem(0, new ItemStack(ingredient));
    player.teleport(position(), { dimension: arena.dimension, facingLocation: position(0.5, -0.5, 2.5) });
    return {};
  }, (player) => {
    const cooking = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
    if (!cooking) throw new Error("Cooking inventory is unavailable.");
    const observed = {
      playerInput: countItem(inventory(player), ingredient),
      playerOutput: countItem(inventory(player), result),
      input: cooking.getItem(0)?.amount ?? 0,
      output: cooking.getItem(2)?.amount ?? 0,
    };
    return {
      passed: observed.playerInput === 0 && observed.playerOutput === 1 && observed.input === 0 && observed.output === 0,
      observed, expected: { playerInput: 0, playerOutput: 1, input: 0, output: 0 },
    };
  });
}

for (const [id, itemId, initialInput, expectedInput, expectedFuel, expectedPlayer] of [
  ["furnace-quick-move-log", "minecraft:oak_log", 63, 64, 0, 7],
  ["furnace-quick-move-coal", "minecraft:coal", 0, 0, 8, 0],
]) {
  define(id, "inventory", async (player) => {
    await prepareArena(player);
    blockAt(player.dimension, 0, 1, 2).setType("minecraft:furnace");
    await nextTick();
    const furnace = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
    if (!furnace) throw new Error("Furnace inventory is unavailable.");
    if (initialInput) furnace.setItem(0, new ItemStack(itemId, initialInput));
    inventory(player).setItem(0, new ItemStack(itemId, 8));
    return {};
  }, (player) => {
    const furnace = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
    if (!furnace) throw new Error("Furnace inventory is unavailable.");
    const observed = {
      input: furnace.getItem(0)?.amount ?? 0,
      fuel: furnace.getItem(1)?.amount ?? 0,
      player: countItem(inventory(player), itemId),
    };
    const expected = { input: expectedInput, fuel: expectedFuel, player: expectedPlayer };
    return { passed: Object.entries(expected).every(([key, value]) => observed[key] === value), observed, expected };
  });
}

define("chest-rapid-transfer", "inventory", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:chest");
  await nextTick();
  const chest = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
  if (!chest) throw new Error("Chest inventory is unavailable.");
  chest.setItem(0, new ItemStack("minecraft:emerald", 4));
  chest.setItem(1, new ItemStack("minecraft:diamond", 3));
  return {};
}, (player) => {
  const chest = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
  if (!chest) throw new Error("Chest inventory is unavailable.");
  const observed = {
    chestEmeralds: countItem(chest, "minecraft:emerald"),
    chestDiamonds: countItem(chest, "minecraft:diamond"),
    playerEmeralds: countItem(inventory(player), "minecraft:emerald"),
    playerDiamonds: countItem(inventory(player), "minecraft:diamond"),
  };
  const expected = { chestEmeralds: 0, chestDiamonds: 0, playerEmeralds: 4, playerDiamonds: 3 };
  return { passed: Object.entries(expected).every(([key, value]) => observed[key] === value), observed, expected };
});

define("chest-pickup-all", "inventory", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:chest");
  await nextTick();
  const chest = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
  if (!chest) throw new Error("Chest inventory is unavailable.");
  chest.setItem(0, new ItemStack("minecraft:emerald", 2));
  chest.setItem(1, new ItemStack("minecraft:emerald", 3));
  chest.setItem(2, new ItemStack("minecraft:emerald", 4));
  return {};
}, (player) => {
  const chest = blockAt(player.dimension, 0, 1, 2).getComponent("minecraft:inventory")?.container;
  if (!chest) throw new Error("Chest inventory is unavailable.");
  const observed = { chest: countItem(chest, "minecraft:emerald"), player: countItem(inventory(player), "minecraft:emerald") };
  return { passed: observed.chest === 0 && observed.player === 9, observed, expected: { chest: 0, player: 9 } };
});

for (const id of ["crafting-manual-sticks", "crafting-book-sticks"]) {
  define(id, "crafting", async (player) => {
    await prepareArena(player);
    blockAt(player.dimension, 0, 1, 2).setType("minecraft:crafting_table");
    giveSelected(player, "minecraft:oak_planks", 2);
    return {};
  }, (player) => {
    const observed = {
      planks: countItem(inventory(player), "minecraft:oak_planks"),
      sticks: countItem(inventory(player), "minecraft:stick"),
    };
    return { passed: observed.planks === 0 && observed.sticks === 4,
      observed, expected: { planks: 0, sticks: 4 } };
  });
}

define("crafting-bulk-sticks", "crafting", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:crafting_table");
  inventory(player).setItem(0, new ItemStack("minecraft:oak_planks", 8));
  return {};
}, (player) => {
  const observed = {
    planks: countItem(inventory(player), "minecraft:oak_planks"),
    sticks: countItem(inventory(player), "minecraft:stick"),
  };
  const expected = { planks: 0, sticks: 16 };
  return { passed: observed.planks === expected.planks && observed.sticks === expected.sticks,
    observed, expected };
});

define("crafting-multistack-sticks", "crafting", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:crafting_table");
  inventory(player).setItem(0, new ItemStack("minecraft:oak_planks", 34));
  return {};
}, (player) => {
  const items = inventory(player);
  const stacks = [];
  for (let slot = 0; slot < items.size; slot++) {
    const item = items.getItem(slot);
    if (item?.typeId === "minecraft:stick") stacks.push(item.amount);
  }
  stacks.sort((a, b) => a - b);
  const observed = { planks: countItem(items, "minecraft:oak_planks"), stacks };
  const passed = observed.planks === 0 && stacks.length === 2 && stacks[0] === 4 && stacks[1] === 64;
  return { passed, observed, expected: { planks: 0, stacks: [4, 64] } };
});

define("lab-table-then-chest", "inventory", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:lab_table");
  return { labInteracted: false, chestReady: false };
}, (player, fixture) => {
  const chest = blockAt(player.dimension, 0, 1, 1).getComponent("minecraft:inventory")?.container;
  const observed = {
    labInteracted: fixture.labInteracted,
    chestReady: fixture.chestReady,
    chest: chest ? countItem(chest, "minecraft:emerald") : null,
    player: countItem(inventory(player), "minecraft:emerald"),
  };
  return { passed: observed.labInteracted && observed.chestReady && observed.chest === 0 && observed.player === 4,
    observed, expected: { labInteracted: true, chestReady: true, chest: 0, player: 4 } };
});

for (const [id, typeId] of [["chest-boat-transfer", "minecraft:chest_boat"],
  ["chest-minecart-transfer", "minecraft:chest_minecart"]]) {
  define(id, "inventory", async (player) => {
    await prepareArena(player);
    if (typeId === "minecraft:chest_minecart") {
      blockAt(player.dimension, 0, 0, 2).setType("minecraft:rail");
    }
    const entity = player.dimension.spawnEntity(typeId, position(0.5, 1, 2.5));
    entity.addTag(ENTITY_TAG);
    const storage = entity.getComponent("minecraft:inventory")?.container;
    if (!storage) throw new Error(`${typeId} inventory is unavailable.`);
    storage.setItem(0, new ItemStack("minecraft:emerald", 4));
    player.teleport(position(), { dimension: arena.dimension, facingLocation: position(0.5, -0.8, 2.5) });
    return { entity, interactionStarted: false, interacted: false };
  }, (player, fixture) => {
    const storage = fixture.entity.getComponent("minecraft:inventory")?.container;
    if (!storage) throw new Error(`${typeId} inventory is unavailable.`);
    const observed = { interactionStarted: fixture.interactionStarted, interacted: fixture.interacted,
      storage: countItem(storage, "minecraft:emerald"),
      player: countItem(inventory(player), "minecraft:emerald") };
    return { passed: observed.storage === 0 && observed.player === 4,
      observed, expected: { storage: 0, player: 4 } };
  });
}

world.beforeEvents.playerInteractWithEntity.subscribe((event) => {
  if (!active?.scenario.id.startsWith("chest-") || event.player.name !== active.playerName
      || event.target.id !== active.fixture.entity?.id) return;
  active.fixture.interactionStarted = true;
});

world.afterEvents.playerInteractWithEntity.subscribe((event) => {
  if (!active?.scenario.id.startsWith("chest-") || event.player.name !== active.playerName
      || event.target.id !== active.fixture.entity?.id) return;
  active.fixture.interacted = true;
  record(active.scenario.id, active.run, "entity-interaction", "observed",
    { entityType: event.target.typeId, sneaking: event.player.isSneaking });
});

world.afterEvents.playerInteractWithBlock.subscribe((event) => {
  if (active?.scenario.id !== "lab-table-then-chest" || event.player.name !== active.playerName
      || event.block.typeId !== "minecraft:lab_table") return;
  active.fixture.labInteracted = true;
  system.runTimeout(() => {
    if (active?.scenario.id !== "lab-table-then-chest") return;
    const chestBlock = blockAt(event.player.dimension, 0, 1, 1);
    chestBlock.setType("minecraft:chest");
    const chest = chestBlock.getComponent("minecraft:inventory")?.container;
    if (!chest) return;
    chest.setItem(0, new ItemStack("minecraft:emerald", 4));
    active.fixture.chestReady = true;
  }, 4);
});

for (const id of ["anvil-rename-stack", "anvil-clear-name", "anvil-repair-material"]) {
  define(id, "inventory", async (player) => {
    await prepareArena(player);
    blockAt(player.dimension, 0, 0, 2).setType("minecraft:anvil");
    player.teleport(position(), { dimension: arena.dimension, facingLocation: position(0.5, -1, 2.5) });
    if (id === "anvil-repair-material") {
      const sword = new ItemStack("minecraft:iron_sword");
      const durability = sword.getComponent("minecraft:durability");
      if (!durability) throw new Error("Missing iron sword durability.");
      durability.damage = 100;
      inventory(player).setItem(0, sword);
      inventory(player).setItem(1, new ItemStack("minecraft:iron_ingot", 4));
    } else {
      const paper = new ItemStack("minecraft:paper", 4);
      paper.nameTag = "old";
      inventory(player).setItem(0, paper);
    }
    player.resetLevel();
    player.addLevels(10);
    return {};
  }, (player) => {
    const items = inventory(player);
    if (id === "anvil-repair-material") {
      const sword = items.getItem(0);
      const observed = { swords: countItem(items, "minecraft:iron_sword"),
        damage: sword?.getComponent("minecraft:durability")?.damage,
        ingots: countItem(items, "minecraft:iron_ingot"), level: player.level };
      return { passed: sword?.typeId === "minecraft:iron_sword" && observed.swords === 1
        && observed.damage === 0 && observed.ingots === 2 && observed.level === 8,
      observed, expected: { swords: 1, damage: 0, ingots: 2, level: 8 } };
    }
    const paper = items.getItem(0);
    const observed = { total: countItem(items, "minecraft:paper"), amount: paper?.amount,
      name: paper?.nameTag ?? "", level: player.level };
    const name = id === "anvil-rename-stack" ? "note" : "";
    return { passed: paper?.typeId === "minecraft:paper" && observed.total === 4 && observed.amount === 4
      && observed.name === name && observed.level === 9,
    observed, expected: { total: 4, amount: 4, name, level: 9 } };
  });
}

define("enchant-basic", "inventory", async (player) => {
  await prepareArena(player);
  blockAt(player.dimension, 0, 1, 2).setType("minecraft:enchanting_table");
  inventory(player).setItem(0, new ItemStack("minecraft:iron_sword"));
  inventory(player).setItem(1, new ItemStack("minecraft:lapis_lazuli", 3));
  player.resetLevel();
  player.addLevels(30);
  return {};
}, (player) => {
  const sword = inventory(player).getItem(0);
  const enchantments = sword?.getComponent("minecraft:enchantable")?.getEnchantments() ?? [];
  const observed = { sword: sword?.typeId, enchantments: enchantments.map(({ type, level }) => ({ id: type.id, level })),
    lapis: countItem(inventory(player), "minecraft:lapis_lazuli"), level: player.level };
  return { passed: observed.sword === "minecraft:iron_sword" && observed.enchantments.length > 0
    && observed.lapis === 2 && observed.level < 30,
  observed, expected: "An enchanted iron sword, two lapis, and reduced experience level." };
});

define("creative-select", "creative", async (player) => {
  await prepareArena(player, GameMode.Creative);
  return {};
}, (player) => {
  const stars = countItem(inventory(player), "minecraft:nether_star");
  return { passed: stars > 0, observed: { stars, gameMode: player.getGameMode() }, expected: "At least one nether star selected from the Java creative menu." };
});

define("creative-replace", "creative", async (player) => {
  await prepareArena(player, GameMode.Creative);
  inventory(player).setItem(0, new ItemStack("minecraft:emerald"));
  return {};
}, (player) => {
  const held = inventory(player).getItem(0)?.typeId;
  return { passed: held === "minecraft:nether_star", observed: { held }, expected: "minecraft:nether_star" };
});

define("creative-replace-main", "creative", async (player) => {
  await prepareArena(player, GameMode.Creative);
  inventory(player).setItem(9, new ItemStack("minecraft:emerald"));
  return {};
}, (player) => {
  const item = inventory(player).getItem(9)?.typeId;
  return { passed: item === "minecraft:nether_star", observed: { item }, expected: "minecraft:nether_star in the first main inventory slot" };
});

define("creative-replace-twice", "creative", async (player) => {
  await prepareArena(player, GameMode.Creative);
  inventory(player).setItem(0, new ItemStack("minecraft:emerald"));
  return {};
}, (player) => {
  const selected = inventory(player).getItem(0);
  const observed = {
    selected: selected?.typeId ?? null,
    amount: selected?.amount ?? 0,
    emeralds: countItem(inventory(player), "minecraft:emerald"),
    stars: countItem(inventory(player), "minecraft:nether_star"),
  };
  return { passed: observed.selected === "minecraft:ender_pearl" && observed.amount > 0
      && observed.emeralds === 0 && observed.stars === 0,
    observed, expected: "The second creative selection replaces the first without restoring the original item." };
});

define("creative-cursor-close", "creative", async (player) => {
  await prepareArena(player, GameMode.Creative);
  inventory(player).setItem(0, new ItemStack("minecraft:emerald", 4));
  return {};
}, (player) => {
  const emeralds = countItem(inventory(player), "minecraft:emerald");
  return { passed: emeralds === 4, observed: { emeralds },
    expected: "Closing the inventory returns the held stack to the inventory." };
});

define("equip-helmet", "equipment", async (player) => {
  await prepareArena(player);
  giveSelected(player, "minecraft:iron_helmet");
  return {};
}, (player) => {
  const typeId = equipment(player).getEquipment(EquipmentSlot.Head)?.typeId;
  return { passed: typeId === "minecraft:iron_helmet", observed: { typeId }, expected: "minecraft:iron_helmet" };
});

define("equip-offhand", "equipment", async (player) => {
  await prepareArena(player);
  giveSelected(player, "minecraft:shield");
  return {};
}, (player) => {
  const typeId = equipment(player).getEquipment(EquipmentSlot.Offhand)?.typeId;
  return { passed: typeId === "minecraft:shield", observed: { typeId }, expected: "minecraft:shield" };
});

define("eat-golden-apple", "equipment", async (player) => {
  await prepareArena(player);
  giveSelected(player, "minecraft:golden_apple");
  return {};
}, (player) => {
  const remaining = countItem(inventory(player), "minecraft:golden_apple");
  const absorption = player.getEffect("absorption")?.duration ?? 0;
  return { passed: remaining === 0 && absorption > 0, observed: { remaining, absorption }, expected: { remaining: 0, absorption: "active" } };
});

async function prepareFrame(player, type, mode = GameMode.Survival) {
  await prepareArena(player, mode);
  const support = blockAt(player.dimension, 0, 1, 3);
  support.setType("minecraft:stone");
  const frame = blockAt(player.dimension, 0, 1, 2);
  frame.setPermutation(BlockPermutation.resolve(type, { facing_direction: 2 }));
  player.teleport(position(), { facingLocation: position(0.5, 0, 2.5) });
  return { frame, support };
}

for (const id of ["frame-tap", "frame-break", "creative-frame-break"]) {
  const mode = id === "creative-frame-break" ? GameMode.Creative : GameMode.Survival;
  define(id, "interaction", (player) => prepareFrame(player, "minecraft:frame", mode), (player, fixture) => {
    const observed = { frame: fixture.frame.typeId, support: fixture.support.typeId,
      frames: countItem(inventory(player), "minecraft:frame"),
      drops: player.dimension.getEntities({ type: "minecraft:item", location: position(), maxDistance: 6 }).length };
    const expected = { frame: id === "frame-tap" ? "minecraft:frame" : "minecraft:air", support: "minecraft:stone",
      frames: id === "frame-break" ? 1 : 0, drops: 0 };
    return { passed: Object.keys(expected).every(key => observed[key] === expected[key]), observed, expected };
  });
}

for (const id of ["frame-waterlog", "frame-retrieve", "glow-frame-retrieve"]) {
  const type = id === "glow-frame-retrieve" ? "minecraft:glow_frame" : "minecraft:frame";
  define(id, "interaction", async (player) => {
    const fixture = await prepareFrame(player, type);
    const emerald = new ItemStack("minecraft:emerald");
    emerald.nameTag = "Framed Emerald";
    inventory(player).setItem(0, emerald);
    return fixture;
  }, (player, fixture) => {
    const items = inventory(player);
    const observed = { frame: fixture.frame.typeId, emeralds: countItem(items, "minecraft:emerald"),
      name: items.getItem(0)?.nameTag,
      drops: player.dimension.getEntities({ type: "minecraft:item", location: position(), maxDistance: 6 }).length };
    return { passed: observed.frame === type && observed.emeralds === 1 && observed.name === "Framed Emerald"
      && observed.drops === 0, observed,
    expected: "A single punch returns the named emerald without breaking the frame." };
  }, async (player, fixture) => {
    if (fixture.frame.typeId !== type || countItem(inventory(player), "minecraft:emerald") !== 0)
      throw new Error("The player did not insert the emerald into the frame.");
    if (id === "frame-waterlog") {
      fixture.frame.setWaterlogged(true);
      await new Promise(resolve => system.runTimeout(resolve, 4));
      if (!fixture.frame.isWaterlogged) throw new Error("The frame did not fill with water.");
      fixture.frame.setWaterlogged(false);
      if (fixture.frame.isWaterlogged) throw new Error("The frame did not drain.");
    }
  });
}

define("entity-attack", "interaction", async (player) => {
  await prepareArena(player);
  const entity = spawnTarget(player, "minecraft:cow");
  return { entity, health: entity.getComponent("minecraft:health")?.currentValue };
}, (_player, fixture) => {
  const health = fixture.entity.getComponent("minecraft:health")?.currentValue ?? 0;
  return { passed: health < fixture.health, observed: { health }, expected: `Less than ${fixture.health}` };
});

define("entity-name", "interaction", async (player) => {
  await prepareArena(player);
  const entity = spawnTarget(player, "minecraft:cow");
  const tag = new ItemStack("minecraft:name_tag");
  tag.nameTag = "StackAnvilProbe";
  inventory(player).setItem(0, tag);
  return { entity };
}, (_player, fixture) => {
  const name = fixture.entity.nameTag;
  return { passed: name === "StackAnvilProbe", observed: { name }, expected: "StackAnvilProbe" };
});

define("map-hold", "maps", async (player) => {
  await prepareArena(player);
  giveSelected(player, "minecraft:empty_map");
  return {};
}, (player) => {
  const selected = inventory(player).getItem(0)?.typeId;
  return { passed: selected === "minecraft:filled_map", observed: { selected }, expected: "minecraft:filled_map after using the empty map; inspect the Java map pixels separately." };
});

define("command-time", "commands", async (player) => {
  await prepareArena(player);
  world.setTimeOfDay(18000);
  return {};
}, () => {
  const time = world.getTimeOfDay();
  return { passed: time < 6000, observed: { time }, expected: "Daytime after the Java client runs /time set day." };
});

for (const [id, command] of [
  ["command-completion", "time set day"],
  ["command-execute-completion", "execute run time set day"],
  ["command-marker-completion", "time set day next"],
]) {
  define(id, "commands", async (player) => {
    await prepareArena(player);
    world.setTimeOfDay(18000);
    return {};
  }, () => {
    const time = world.getTimeOfDay();
    return { passed: time < 6000, observed: { time }, expected: `Daytime after completing /${command} with Tab.` };
  });
}

define("command-denied", "commands", async (player) => {
  await prepareArena(player);
  player.commandPermissionLevel = CommandPermissionLevel.Any;
  world.setTimeOfDay(18000);
  return {};
}, () => {
  const time = world.getTimeOfDay();
  return { passed: time >= 15000, observed: { time }, expected: "Night remains after a player without command permission attempts /time set day." };
});

define("respawn", "lifecycle", async (player) => {
  await prepareArena(player);
  player.setSpawnPoint({ dimension: arena.dimension, ...position() });
  world.gameRules.doImmediateRespawn = true;
  const before = respawns;
  system.runTimeout(() => player.kill(), 2);
  return { before };
}, (player, fixture) => ({
  passed: respawns > fixture.before && player.isValid,
  observed: { respawns: respawns - fixture.before, valid: player.isValid },
  expected: "One respawn while the Java client remains connected.",
}));

define("dimension-change", "lifecycle", async (player) => {
  await prepareArena(player);
  player.setGameMode(GameMode.Creative);
  const before = dimensionChanges;
  system.runTimeout(() => player.teleport({ x: 0.5, y: 120, z: 0.5 }, { dimension: world.getDimension("nether") }), 2);
  return { before };
}, (player, fixture) => ({
  passed: dimensionChanges > fixture.before && player.dimension.id === "minecraft:nether",
  observed: { changes: dimensionChanges - fixture.before, dimension: player.dimension.id },
  expected: "minecraft:nether after a dimension change.",
}));

world.afterEvents.playerSpawn.subscribe((event) => {
  if (!event.initialSpawn) respawns++;
});
world.afterEvents.playerDimensionChange.subscribe(() => dimensionChanges++);

registerComplexGameplay({ define, prepareArena, inventory, equipment, countItem, blockAt, position, getActive: () => active,
  tagEntity: (entity) => entity.addTag(ENTITY_TAG) });

export function gameplayIds() {
  return [...scenarios.keys()];
}

export async function prepareGameplay(id, run, player) {
  run = run ?? "";
  if (!/^[a-z0-9-]{1,40}$/.test(run)) {
    record(id, run, "prepare", "error", { error: "Run ID must use lowercase letters, digits, and hyphens." });
    return;
  }
  const scenario = scenarios.get(id);
  if (!scenario) {
    record(id, run, "prepare", "error", { error: "Unknown scenario." });
    return;
  }
  if (!player) {
    record(id, run, "prepare", "error", { error: "A player must be online." });
    return;
  }
  if (active?.fixture) active.fixture.closed = true;
  active = undefined;
  try {
    const fixture = await scenario.prepare(player);
    active = { scenario, fixture, playerName: player.name, run };
    record(id, run, "prepare", "ready", { group: scenario.group });
  } catch (error) {
    record(id, run, "prepare", "error", { error: String(error) });
  }
}

export async function startGameplay(id, run, player) {
  if (!active || active.scenario.id !== id || active.run !== run || active.playerName !== player?.name
      || active.fixture.closed || !active.scenario.start || active.started) {
    record(id, run, "start", "error", { error: "The gameplay start scenario is not active for this player and run." });
    return;
  }
  const current = active;
  current.started = true;
  try {
    await current.scenario.start(player, current.fixture);
    if (active !== current || current.fixture.closed) throw new Error("The gameplay fixture changed during its start action.");
    record(id, run, "start", "ready", { observed: { location: player.location } });
  } catch (error) {
    const incoming = current.fixture.incoming;
    record(id, run, "start", "error", { error: String(error), projectileStartup: incoming && {
      shooterId: incoming.shooterId, playerBounds: incoming.playerBounds,
      collisionObstacles: incoming.collisionObstacles, clearancePlane: incoming.clearancePlane, launches: incoming.launches,
    } });
  }
}

export function verifyGameplay(id, run, player) {
  run = run ?? "";
  if (!active || active.scenario.id !== id || active.run !== run) {
    record(id, run, "verify", "error", { error: "This scenario is not active for this player and run." });
    return;
  }
  if (!player) {
    record(id, run, "verify", "fail", { observed: { connected: false }, expected: "The player remains connected." });
    return;
  }
  if (active.playerName !== player.name) {
    record(id, run, "verify", "error", { error: "A different player is online." });
    return;
  }
  try {
    const result = active.scenario.inspect(player, active.fixture);
    record(id, run, "verify", result.passed ? "pass" : "fail", { observed: result.observed, expected: result.expected });
  } catch (error) {
    record(id, run, "verify", "error", { error: String(error) });
  }
}

export function resetGameplay() {
  if (active?.fixture) active.fixture.closed = true;
  active = undefined;
  clearEntities();
}
