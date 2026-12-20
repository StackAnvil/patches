import { Array as Arr, Number as Num } from "effect";

export const complexGameplayCaseIds = [
  "pearl-wind-charge",
  "pearl-wind-charge-moving",
  "eat-moving-repeat",
  "eat-moving-last",
  "bow-release",
  "bow-cancel",
  "bow-no-ammo",
  "crossbow-load",
  "crossbow-retain",
  "crossbow-fire",
  "splash-potion-throw",
  "lingering-potion-throw",
  "frame-tap",
  "frame-break",
  "creative-frame-break",
  "frame-waterlog",
  "frame-retrieve",
  "glow-frame-retrieve",
  "fall-stone",
  "fall-hay",
  "fall-honey",
  "fall-hay-high",
  "fall-slime",
  "powder-snow-sink",
  "powder-snow-boots",
  "movement-slide-honey",
  "movement-jump-honey",
  "movement-walk-honey",
  "movement-web-berry",
  "movement-berry-web",
  "movement-sprint-jump",
  "movement-air-knockback",
  "movement-corner-place",
  "movement-jump-bridge",
  "movement-sprint-bridge",
  "movement-wind-jump",
  "movement-wind-late",
  "movement-diagonal-sprint",
  "movement-low-ceiling",
  "movement-sprint-reset",
  "water-forward",
  "creative-flight-ascend",
  "bow-short-release",
  "bow-water-release",
  "crossbow-cancel",
  "crossbow-no-ammo",
  "splash-potion-speed",
  "lingering-potion-slowness",
  "fireball-hit",
  "fireball-dodge",
  "fireball-reflect",
  "small-fireball-hit",
  "small-fireball-dodge",
  "water-current",
  "lava-current",
  "lava-forward",
  "bubble-column-up",
  "bubble-column-down",
  "bow-hit",
  "crossbow-hit",
  "bow-infinity",
  "bow-infinity-no-ammo",
  "crossbow-multishot",
  "crossbow-quick-charge-1",
  "crossbow-quick-charge-2",
  "crossbow-quick-charge-3",
  "crossbow-piercing-0",
  "crossbow-piercing-1",
  "crossbow-piercing-4",
  "bow-knockback-release",
  "bow-knockback-cancel",
  "crossbow-knockback-fire",
  "crossbow-knockback-cancel",
  "bow-server-slot-use",
  "crossbow-server-slot-use",
  "fishing-early-reel",
  "fishing-entity-reel",
] as const;

export type RangedAction = "start" | "release" | "complete" | "stop" | "use";
export interface RangedExpectation {
  consumed?: number;
  projectileCount?: number;
  minChargeTicks?: number | undefined;
  maxChargeTicks?: number | undefined;
}
export interface RangedTarget {
  id: string;
  healthBefore: number;
  healthAfter: number;
  damage: { tick: number; amount: number; projectile?: string | undefined }[];
}
export interface RangedObservation {
  item: string;
  ammunition: string;
  initialCount: number;
  remainingCount: number;
  events: { action: RangedAction; tick: number; remainingUseTicks?: number | undefined }[];
  slots?: { slot: number; tick: number }[];
  projectiles: { id: string; tick: number; type: string; speed: number }[];
  impacts?: {
    id: string;
    tick: number;
    location: { x: number; y: number; z: number };
    target?: string | undefined;
  }[];
  effects?: { tick: number; type: string; amplifier: number; duration: number }[];
  clouds?: { id: string; tick: number; location: { x: number; y: number; z: number } }[];
  target?: RangedTarget;
  targets?: RangedTarget[];
  error?: string;
}

export interface ServerSlotUse {
  pending: boolean;
  selection?: { tick: number; from: number; to: number } | undefined;
  followup: RangedObservation;
}

/** Distance between the largest and smallest value. Like `Math.max() - Math.min()`, no values give `-Infinity`. */
export function spread(values: readonly number[]): number {
  return Arr.isReadonlyArrayNonEmpty(values)
    ? Arr.max(values, Num.Order) - Arr.min(values, Num.Order)
    : -Infinity;
}

/**
 * A forced switch must cancel charging. Native 1.26.60.5 keeps the held use on the newly selected stack: it throws
 * a snowball within a few ticks of the switch while the button is still down, repeating every 200 ms until release,
 * and the later press throws one more.
 */
export function serverSlotUsePasses(
  ranged: RangedObservation,
  switched: ServerSlotUse | undefined,
): boolean {
  if (!switched?.selection || !rangedObservationPasses("cancel", ranged)) return false;
  const selection = switched.selection;
  const { followup } = switched;
  const start = ranged.events.find((event) => event.action === "start");
  const uses = followup.events.filter((event) => event.action === "use").map((event) => event.tick);
  const pressed = uses.at(-1);
  const held = uses.slice(0, -1);
  const first = held[0];
  if (!start || pressed === undefined || first === undefined) return false;
  return (
    !followup.error &&
    followup.initialCount - followup.remainingCount === uses.length &&
    followup.projectiles.length === uses.length &&
    followup.projectiles.every((projectile) => projectile.type === followup.item) &&
    Number.isInteger(selection.tick) &&
    selection.tick > start.tick &&
    selection.from === 0 &&
    selection.to === 1 &&
    first > selection.tick &&
    first <= selection.tick + 6 &&
    held.every((tick, index) => {
      const gap = tick - (held[index - 1] ?? tick - 4);
      return Num.between(gap, { minimum: 4, maximum: 5 });
    }) &&
    pressed - (held.at(-1) ?? first) >= 6 &&
    !!ranged.slots?.some(
      (entry) => entry.slot === 1 && entry.tick >= selection.tick && entry.tick <= first,
    )
  );
}

/** One arrow must hit the ordered chain and leave the next target untouched. */
export function rangedPiercingPasses(observation: RangedObservation, hitCount: number): boolean {
  if (!Number.isInteger(hitCount) || hitCount < 1 || !rangedObservationPasses("fire", observation))
    return false;
  const targets = observation.targets;
  if (
    !targets ||
    targets.length !== hitCount + 1 ||
    new Set(targets.map((target) => target.id)).size !== targets.length
  )
    return false;
  const [shot] = observation.projectiles;
  if (!shot) return false;
  let previousTick = shot.tick;
  for (const [index, target] of targets.entries()) {
    if (
      !target.id ||
      !Number.isFinite(target.healthBefore) ||
      !Number.isFinite(target.healthAfter) ||
      target.healthBefore <= 0 ||
      target.healthAfter < 0
    )
      return false;
    const contacts = observation.impacts?.filter((impact) => impact.target === target.id) ?? [];
    if (index === hitCount) {
      if (
        contacts.length > 0 ||
        target.damage.length > 0 ||
        target.healthBefore !== target.healthAfter
      )
        return false;
      continue;
    }
    if (
      contacts.length !== 1 ||
      target.damage.length !== 1 ||
      target.healthAfter >= target.healthBefore
    )
      return false;
    const [contact] = contacts;
    const [damage] = target.damage;
    if (
      !contact ||
      !damage ||
      contact.id !== shot.id ||
      !Number.isInteger(contact.tick) ||
      contact.tick < previousTick ||
      damage.projectile !== shot.id ||
      !Number.isInteger(damage.tick) ||
      damage.tick < shot.tick ||
      !Number.isFinite(damage.amount) ||
      damage.amount <= 0
    )
      return false;
    previousTick = contact.tick;
  }
  return true;
}

export function rangedHitPasses(mode: "release" | "fire", observation: RangedObservation): boolean {
  if (!rangedObservationPasses(mode, observation)) return false;
  const [shot] = observation.projectiles;
  const target = observation.target;
  return (
    !!shot &&
    !!target &&
    Number.isFinite(target.healthBefore) &&
    Number.isFinite(target.healthAfter) &&
    target.healthBefore > 0 &&
    target.healthAfter >= 0 &&
    target.healthAfter < target.healthBefore &&
    !!observation.impacts?.some(
      (hit) => hit.id === shot.id && hit.target === target.id && hit.tick >= shot.tick,
    ) &&
    target.damage.some(
      (event) => event.projectile === shot.id && event.amount > 0 && event.tick >= shot.tick,
    )
  );
}

export function potionImpactPasses(
  observation: RangedObservation,
  effect: string,
  lingering: boolean,
): boolean {
  if (!rangedObservationPasses("throw", observation)) return false;
  const [projectile] = observation.projectiles;
  if (!projectile) return false;
  const impact = observation.impacts?.find(
    (hit) => hit.id === projectile.id && Number.isInteger(hit.tick) && hit.tick >= projectile.tick,
  );
  if (!impact) return false;
  const applied = observation.effects?.find(
    (entry) =>
      entry.type === effect &&
      Number.isInteger(entry.tick) &&
      entry.tick >= impact.tick &&
      Number.isFinite(entry.duration) &&
      entry.duration > 0 &&
      entry.amplifier === 0,
  );
  if (!applied) return false;
  return (
    !lingering ||
    !!observation.clouds?.some(
      (cloud) =>
        cloud.id &&
        Number.isInteger(cloud.tick) &&
        cloud.tick >= impact.tick &&
        Math.hypot(
          cloud.location.x - impact.location.x,
          cloud.location.y - impact.location.y,
          cloud.location.z - impact.location.z,
        ) < 4,
    )
  );
}

/** A server observation contract, without assuming Java's charge or damage formulas. */
export function rangedObservationPasses(
  mode: "release" | "cancel" | "empty" | "load" | "fire" | "retain" | "throw",
  observation: RangedObservation,
  expectation: RangedExpectation = {},
): boolean {
  const { initialCount, remainingCount, events, projectiles, error } = observation;
  if (
    error ||
    !Number.isInteger(initialCount) ||
    !Number.isInteger(remainingCount) ||
    initialCount < 0 ||
    remainingCount < 0 ||
    remainingCount > initialCount ||
    events.some((event) => !Number.isInteger(event.tick) || event.tick < 0) ||
    projectiles.some(
      (projectile) =>
        !projectile.id ||
        !Number.isInteger(projectile.tick) ||
        projectile.tick < 0 ||
        !Number.isFinite(projectile.speed) ||
        projectile.speed <= 0,
    ) ||
    new Set(projectiles.map((projectile) => projectile.id)).size !== projectiles.length
  )
    return false;
  const started = events.find((event) => event.action === "start");
  const released =
    started && events.find((event) => event.action === "release" && event.tick > started.tick);
  const completed =
    started && events.find((event) => event.action === "complete" && event.tick > started.tick);
  const used = events.find((event) => event.action === "use");
  const consumed = expectation.consumed ?? 1;
  const projectileCount = expectation.projectileCount ?? 1;
  if (
    !Number.isInteger(consumed) ||
    consumed < 0 ||
    !Number.isInteger(projectileCount) ||
    projectileCount < 1 ||
    [expectation.minChargeTicks, expectation.maxChargeTicks].some(
      (ticks) => ticks !== undefined && (!Number.isInteger(ticks) || ticks < 1),
    ) ||
    (expectation.minChargeTicks !== undefined &&
      expectation.maxChargeTicks !== undefined &&
      expectation.minChargeTicks > expectation.maxChargeTicks)
  )
    return false;
  const expectedType = mode === "throw" ? observation.item : "minecraft:arrow";
  const projectilesAfter = (tick: number) =>
    projectiles.length === projectileCount &&
    projectiles.every(
      (projectile) => projectile.type === expectedType && projectile.tick >= tick,
    ) &&
    spread(projectiles.map((projectile) => projectile.tick)) <= 1;
  const chargePasses = (end: { tick: number } | undefined): end is { tick: number } =>
    !!end &&
    !!started &&
    (expectation.minChargeTicks === undefined ||
      end.tick - started.tick >= expectation.minChargeTicks) &&
    (expectation.maxChargeTicks === undefined ||
      end.tick - started.tick <= expectation.maxChargeTicks);
  const ammunitionPasses = initialCount > 0 && initialCount - remainingCount === consumed;
  switch (mode) {
    case "empty": {
      return initialCount === 0 && remainingCount === 0 && projectiles.length === 0;
    }
    case "cancel": {
      return (
        !!started &&
        !completed &&
        remainingCount === initialCount &&
        projectiles.length === 0 &&
        !!observation.slots?.some((entry) => entry.slot === 1 && entry.tick > started.tick)
      );
    }
    case "load": {
      return chargePasses(completed) && ammunitionPasses && projectiles.length === 0;
    }
    case "fire": {
      return chargePasses(completed) && ammunitionPasses && projectilesAfter(completed.tick);
    }
    case "retain": {
      if (!chargePasses(completed) || !ammunitionPasses || !projectilesAfter(completed.tick))
        return false;
      const away = observation.slots?.find(
        (entry) => entry.slot === 1 && entry.tick > completed.tick,
      );
      const back =
        away && observation.slots?.find((entry) => entry.slot === 0 && entry.tick > away.tick);
      return !!back && projectiles.every((projectile) => projectile.tick >= back.tick);
    }
    case "release": {
      return chargePasses(released) && ammunitionPasses && projectilesAfter(released.tick);
    }
    case "throw": {
      return !!used && ammunitionPasses && projectilesAfter(used.tick);
    }
    default: {
      return mode satisfies never;
    }
  }
}
