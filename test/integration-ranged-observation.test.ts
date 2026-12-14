import { expect, test } from "bun:test";
import { potionImpactPasses, rangedHitPasses, rangedObservationPasses, rangedPiercingPasses, serverSlotUsePasses, type RangedObservation, type ServerSlotUse } from "../src/integration/ranged-observation.ts";

function chargedShot(): RangedObservation {
  return { item: "minecraft:bow", ammunition: "minecraft:arrow", initialCount: 4, remainingCount: 3,
    events: [{ action: "start", tick: 10 }, { action: "release", tick: 35, remainingUseTicks: 71975 }],
    projectiles: [{ id: "owned-arrow", tick: 36, type: "minecraft:arrow", speed: 3 }] };
}

test("a server slot change cancels charging and the held use throws the replacement stack before the next press", () => {
  const ranged = { ...chargedShot(), remainingCount: 4, projectiles: [],
    events: [{ action: "start" as const, tick: 10 }, { action: "stop" as const, tick: 15 }],
    slots: [{ slot: 0, tick: 10 }, { slot: 1, tick: 15 }] };
  const snowball = (id: string, tick: number) => ({ id, tick, type: "minecraft:snowball", speed: 1.5 });
  const switched: ServerSlotUse = { pending: true, selection: { tick: 14, from: 0, to: 1 },
    followup: { item: "minecraft:snowball", ammunition: "minecraft:snowball", initialCount: 4, remainingCount: 2,
      events: [{ action: "use", tick: 17 }, { action: "use", tick: 27 }],
      projectiles: [snowball("held", 17), snowball("pressed", 27)] } };
  expect(serverSlotUsePasses(ranged, switched)).toBe(true);
  for (const selection of [undefined, { tick: 10, from: 0, to: 1 }, { tick: 17, from: 0, to: 1 },
    { tick: 14, from: 2, to: 1 }, { tick: 14, from: 0, to: 2 }]) {
    expect(serverSlotUsePasses(ranged, { ...switched, selection })).toBe(false);
  }
  expect(serverSlotUsePasses({ ...ranged, remainingCount: 3 }, switched)).toBe(false);
  expect(serverSlotUsePasses({ ...ranged, slots: [{ slot: 1, tick: 13 }] }, switched)).toBe(false);
  // Only the later press threw: the held use stopped with the bow.
  expect(serverSlotUsePasses(ranged, { ...switched, followup: { ...switched.followup, remainingCount: 3,
    events: [{ action: "use", tick: 27 }], projectiles: [snowball("pressed", 27)] } })).toBe(false);
  // A held use that repeats at 200 ms before release still passes.
  expect(serverSlotUsePasses(ranged, { ...switched, followup: { ...switched.followup, remainingCount: 1,
    events: [{ action: "use", tick: 17 }, { action: "use", tick: 21 }, { action: "use", tick: 28 }],
    projectiles: [snowball("held", 17), snowball("repeat", 21), snowball("pressed", 28)] } })).toBe(true);
  // The held use started too late after the switch.
  expect(serverSlotUsePasses(ranged, { ...switched, followup: { ...switched.followup,
    events: [{ action: "use", tick: 21 }, { action: "use", tick: 31 }],
    projectiles: [snowball("held", 21), snowball("pressed", 31)] } })).toBe(false);
  expect(serverSlotUsePasses(ranged, { ...switched, followup: { ...switched.followup,
    projectiles: [snowball("held", 17), { ...snowball("pressed", 27), type: "minecraft:arrow" }] } })).toBe(false);
});

test("a shot requires an ordered use cycle, one moving projectile, and one consumed arrow", () => {
  const shot = chargedShot();
  expect(rangedObservationPasses("release", shot)).toBe(true);
  expect(rangedObservationPasses("release", { ...shot, events: [...shot.events].reverse().map((event, i) => ({ ...event, tick: 10 + i })) })).toBe(false);
  expect(rangedObservationPasses("release", { ...shot, projectiles: [{ ...shot.projectiles[0]!, tick: 9 }] })).toBe(false);
  expect(rangedObservationPasses("release", { ...shot, projectiles: [] })).toBe(false);
  expect(rangedObservationPasses("release", { ...shot, projectiles: [...shot.projectiles, ...shot.projectiles] })).toBe(false);
  expect(rangedObservationPasses("release", { ...shot, remainingCount: 4 })).toBe(false);
  expect(rangedObservationPasses("release", { ...shot, projectiles: [{ ...shot.projectiles[0]!, speed: NaN }] })).toBe(false);
  expect(rangedObservationPasses("release", { ...shot, error: "Projectile vanished before observation" })).toBe(false);
});

test("cancelled charging and an empty quiver reject phantom projectiles or consumed ammunition", () => {
  const cancelled = { ...chargedShot(), remainingCount: 4, projectiles: [], events: [{ action: "start" as const, tick: 10 }],
    slots: [{ slot: 0, tick: 10 }, { slot: 1, tick: 15 }] };
  expect(rangedObservationPasses("cancel", cancelled)).toBe(true);
  expect(rangedObservationPasses("cancel", { ...cancelled, events: [] })).toBe(false);
  expect(rangedObservationPasses("cancel", { ...cancelled, slots: [] })).toBe(false);
  expect(rangedObservationPasses("cancel", chargedShot())).toBe(false);
  expect(rangedObservationPasses("empty", { ...cancelled, initialCount: 0, remainingCount: 0 })).toBe(true);
  expect(rangedObservationPasses("empty", { ...chargedShot(), initialCount: 0, remainingCount: 0 })).toBe(false);
});

test("crossbows distinguish loading from firing and require a witnessed loaded hotbar round trip", () => {
  const loaded = { ...chargedShot(), item: "minecraft:crossbow", projectiles: [],
    events: [{ action: "start" as const, tick: 10 }, { action: "complete" as const, tick: 35 }] };
  expect(rangedObservationPasses("load", loaded)).toBe(true);
  expect(rangedObservationPasses("fire", loaded)).toBe(false);
  const fired = { ...loaded, projectiles: [{ id: "bolt", tick: 60, type: "minecraft:arrow", speed: 3 }] };
  expect(rangedObservationPasses("fire", fired)).toBe(true);
  expect(rangedObservationPasses("load", fired)).toBe(false);
  expect(rangedObservationPasses("retain", fired)).toBe(false);
  const slots = [{ slot: 0, tick: 10 }, { slot: 1, tick: 40 }, { slot: 0, tick: 50 }];
  expect(rangedObservationPasses("retain", { ...fired, slots })).toBe(true);
  expect(rangedObservationPasses("retain", { ...fired, slots: [...slots.slice(0, 2), { slot: 0, tick: 70 }] })).toBe(false);
  expect(rangedObservationPasses("retain", { ...fired, slots: [{ slot: 1, tick: 20 }, { slot: 0, tick: 30 }] })).toBe(false);
});

test("Infinity requires an arrow but fires without consuming it", () => {
  const shot = { ...chargedShot(), remainingCount: 4 };
  expect(rangedObservationPasses("release", shot, { consumed: 0 })).toBe(true);
  expect(rangedObservationPasses("release", chargedShot(), { consumed: 0 })).toBe(false);
  expect(rangedObservationPasses("release", { ...shot, initialCount: 0, remainingCount: 0 }, { consumed: 0 })).toBe(false);
});

test("Multishot requires three distinct shots in one volley and consumes one ammunition item", () => {
  const shot = { ...chargedShot(), item: "minecraft:crossbow",
    events: [{ action: "start" as const, tick: 10 }, { action: "complete" as const, tick: 35 }],
    projectiles: ["left", "middle", "right"].map((id) => ({ id, tick: 40, type: "minecraft:arrow", speed: 3 })) };
  expect(rangedObservationPasses("fire", shot, { projectileCount: 3 })).toBe(true);
  expect(rangedObservationPasses("fire", { ...shot, remainingCount: 1 }, { projectileCount: 3 })).toBe(false);
  expect(rangedObservationPasses("fire", { ...shot, projectiles: shot.projectiles.slice(0, 2) }, { projectileCount: 3 })).toBe(false);
  expect(rangedObservationPasses("fire", { ...shot, projectiles: [...shot.projectiles.slice(0, 2), { ...shot.projectiles[2]!, tick: 50 }] }, { projectileCount: 3 })).toBe(false);
  expect(rangedObservationPasses("fire", { ...shot, projectiles: shot.projectiles.map((projectile) => ({ ...projectile, type: "minecraft:fireworks_rocket" })) }, { projectileCount: 3 })).toBe(false);
});

test("Quick Charge rejects a normal reload duration even if the later shot succeeds", () => {
  const shot = { ...chargedShot(), item: "minecraft:crossbow",
    events: [{ action: "start" as const, tick: 10 }, { action: "complete" as const, tick: 20 }] };
  const expected = { minChargeTicks: 9, maxChargeTicks: 11 };
  expect(rangedObservationPasses("fire", shot, expected)).toBe(true);
  expect(rangedObservationPasses("fire", { ...shot, events: [{ action: "start", tick: 10 }, { action: "complete", tick: 35 }] }, expected)).toBe(false);
  expect(rangedObservationPasses("fire", { ...shot, events: [{ action: "start", tick: 10 }, { action: "complete", tick: 11 }] }, expected)).toBe(false);
});

test("thrown potions require a use event and the matching projectile type", () => {
  const potion = { ...chargedShot(), item: "minecraft:splash_potion", ammunition: "minecraft:splash_potion",
    initialCount: 1, remainingCount: 0, events: [{ action: "use" as const, tick: 10 }],
    projectiles: [{ id: "potion", tick: 11, type: "minecraft:splash_potion", speed: 0.5 }] };
  expect(rangedObservationPasses("throw", potion)).toBe(true);
  expect(rangedObservationPasses("throw", { ...potion, projectiles: chargedShot().projectiles })).toBe(false);
  expect(rangedObservationPasses("throw", { ...potion, events: [] })).toBe(false);
});

test("potion effects require a consumed owned impact, and lingering effects require the nearby cloud", () => {
  const location = { x: 0, y: 0, z: 0 };
  const observation: RangedObservation = { item: "minecraft:lingering_potion", ammunition: "minecraft:lingering_potion",
    initialCount: 1, remainingCount: 0, events: [{ action: "use", tick: 10 }],
    projectiles: [{ id: "potion", tick: 11, type: "minecraft:lingering_potion", speed: 0.5 }],
    impacts: [{ id: "potion", tick: 15, location }], effects: [{ tick: 20, type: "minecraft:slowness", duration: 100, amplifier: 0 }],
    clouds: [{ id: "cloud", tick: 15, location }] };
  expect(potionImpactPasses(observation, "minecraft:slowness", true)).toBe(true);
  expect(potionImpactPasses({ ...observation, impacts: [{ id: "another-shot", tick: 15, location }] }, "minecraft:slowness", true)).toBe(false);
  expect(potionImpactPasses({ ...observation, effects: [{ ...observation.effects![0]!, tick: 9 }] }, "minecraft:slowness", true)).toBe(false);
  expect(potionImpactPasses({ ...observation, effects: [{ ...observation.effects![0]!, tick: 12 }] }, "minecraft:slowness", true)).toBe(false);
  expect(potionImpactPasses(observation, "minecraft:speed", true)).toBe(false);
  expect(potionImpactPasses({ ...observation, clouds: [] }, "minecraft:slowness", true)).toBe(false);
  expect(potionImpactPasses({ ...observation, clouds: [{ id: "elsewhere", tick: 15, location: { ...location, x: 10 } }] }, "minecraft:slowness", true)).toBe(false);
  expect(potionImpactPasses({ ...observation, effects: [{ ...observation.effects![0]!, duration: 0 }] }, "minecraft:slowness", true)).toBe(false);
});

test("ranged hits require damage and contact from the launched arrow against the same target", () => {
  const shot: RangedObservation = { ...chargedShot(), impacts: [{ id: "owned-arrow", tick: 40, target: "cow", location: { x: 0, y: 0, z: 4 } }],
    target: { id: "cow", healthBefore: 10, healthAfter: 4, damage: [{ tick: 40, amount: 6, projectile: "owned-arrow" }] } };
  expect(rangedHitPasses("release", shot)).toBe(true);
  expect(rangedHitPasses("release", { ...shot, impacts: [] })).toBe(false);
  expect(rangedHitPasses("release", { ...shot, target: { ...shot.target!, healthAfter: 10 } })).toBe(false);
  expect(rangedHitPasses("release", { ...shot, target: { ...shot.target!, damage: [{ tick: 40, amount: 6, projectile: "another-arrow" }] } })).toBe(false);
  expect(rangedHitPasses("release", { ...shot, impacts: [{ ...shot.impacts![0]!, target: "another-cow" }] })).toBe(false);
});

test("Piercing requires one arrow to damage the ordered chain and stop before the next target", () => {
  const shot: RangedObservation = { ...chargedShot(), item: "minecraft:crossbow",
    events: [{ action: "start", tick: 10 }, { action: "complete", tick: 35 }],
    impacts: [0, 1].map((index) => ({ id: "owned-arrow", target: `target-${index}`, tick: 40 + index,
      location: { x: 0, y: 1, z: 3 + 2 * index } })),
    targets: [0, 1, 2].map((index) => ({ id: `target-${index}`, healthBefore: 100, healthAfter: index < 2 ? 94 : 100,
      damage: index < 2 ? [{ tick: 40 + index, amount: 6, projectile: "owned-arrow" }] : [] })) };
  expect(rangedPiercingPasses(shot, 2)).toBe(true);
  expect(rangedPiercingPasses(shot, 1)).toBe(false);
  expect(rangedPiercingPasses({ ...shot, targets: shot.targets!.slice(0, 2) }, 2)).toBe(false);
  expect(rangedPiercingPasses({ ...shot, targets: [shot.targets![0]!, shot.targets![0]!, shot.targets![2]!] }, 2)).toBe(false);
  expect(rangedPiercingPasses({ ...shot, impacts: [shot.impacts![0]!, { ...shot.impacts![1]!, tick: 39 }] }, 2)).toBe(false);
  expect(rangedPiercingPasses({ ...shot, impacts: [shot.impacts![0]!, { ...shot.impacts![1]!, id: "another-arrow" }] }, 2)).toBe(false);
  expect(rangedPiercingPasses({ ...shot, impacts: [...shot.impacts!, shot.impacts![0]!] }, 2)).toBe(false);
  expect(rangedPiercingPasses({ ...shot, targets: shot.targets!.map((target, index) => index === 1
    ? { ...target, damage: [{ tick: 41, amount: 6, projectile: "another-arrow" }] } : target) }, 2)).toBe(false);
  expect(rangedPiercingPasses({ ...shot, targets: shot.targets!.map((target, index) => index === 2
    ? { ...target, healthAfter: 99, damage: [{ tick: 42, amount: 1, projectile: "owned-arrow" }] } : target) }, 2)).toBe(false);
  expect(rangedPiercingPasses({ ...shot, projectiles: [...shot.projectiles, { ...shot.projectiles[0]!, id: "second-shot" }] }, 2)).toBe(false);
});
