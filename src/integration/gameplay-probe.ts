import type { ChildProcess } from "node:child_process";
import { readFile, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { Number as Num, Schema } from "effect";
import { isOneOf, isRecord, parseJson } from "../guards.ts";
import { root } from "../model.ts";
import { geyserCaseIds, geyserNegativeControlIds } from "./geyser.ts";
import type { createCaptureUi } from "../capture/ui.ts";
import { courseController } from "./realtime-course.ts";
import { groundItemsMatch, hotbarSelection } from "./graphics.ts";
import { complexGameplayCaseIds, spread } from "./ranged-observation.ts";
import type { IncomingProjectileObservation } from "./projectile-observation.ts";
import {
  chestViewport,
  containerPoint,
  containerScales,
  javaInventoryViewport,
  nativeContainerScale,
  type ContainerWindow,
} from "./container-viewport.ts";
import { authoredInventoryCaseIds, isAuthoredInventoryCase } from "./inventory-ui-probe.ts";
import { print, printError } from "../output.ts";

const prefix = "[ViaBedrock Gameplay Probe] ";

const gameplayCaseIds = [
  "movement-left",
  "movement-right",
  "block-break",
  "creative-block-break",
  "block-place",
  "tnt-explosion",
  "water-flow",
  "drop-item",
  "drop-switch",
  "drop-repeat",
  "drop-place",
  "drop-custom-place",
  "drop-transfer",
  "drop-custom-transfer",
  "drop-remainder",
  "inventory-script-slot",
  "inventory-to-hotbar",
  "creative-select",
  "creative-replace",
  "creative-replace-main",
  "creative-replace-twice",
  "creative-cursor-close",
  "equip-helmet",
  "equip-offhand",
  "offhand-remove",
  "offhand-close-cursor",
  "eat-golden-apple",
  "entity-attack",
  "entity-name",
  "map-hold",
  "command-time",
  "command-completion",
  "command-execute-completion",
  "command-marker-completion",
  "command-denied",
  "respawn",
  "dimension-change",
  "chest-transfer",
  ...authoredInventoryCaseIds,
  "chest-rapid-transfer",
  "chest-pickup-all",
  "lab-table-then-chest",
  "chest-boat-transfer",
  "chest-minecart-transfer",
  "furnace-quick-move-log",
  "furnace-quick-move-coal",
  "brewing-stand",
  "brewing-quick-move",
  "furnace-book-cook",
  "smoker-book-cook",
  "blast-furnace-book-cook",
  "enchant-basic",
  "anvil-rename-stack",
  "anvil-clear-name",
  "anvil-repair-material",
  "offhand-ineligible-block",
  "offhand-shield-use",
  "offhand-elytra-rocket",
  "mainhand-elytra-rocket",
  "boat-forward",
  "minecart-dismount",
  "shield-projectile-baseline",
  "shield-projectile-block",
  "armored-zombie-render",
  "native-player-projectiles",
  "native-llama-carpet",
  "native-horse-saddle",
  "native-riders",
  "native-sleeping-villager",
  "native-leash-knot",
  "native-boats",
  "native-thrown-trident",
  "native-dragon-fireball",
  "native-loyalty-trident",
  "native-boat-paddles",
  "native-items",
  "crafting-manual-sticks",
  "crafting-book-sticks",
  "crafting-bulk-sticks",
  "crafting-multistack-sticks",
] as const;

export const allGameplayCaseIds = [
  ...gameplayCaseIds,
  ...complexGameplayCaseIds,
  ...geyserCaseIds,
  "offhand-block-place",
  "realtime-course",
  "native-actor-sweep",
  "native-equipment-variants",
  "native-horse-armor",
  "native-tropical-fish",
] as const;
export type GameplayCaseId = (typeof allGameplayCaseIds)[number];
export type GameplayPhase = "prepare" | "start" | "verify" | "invalidate";

export function gameplayCasesForBackend(geyser: boolean): GameplayCaseId[] {
  return geyser
    ? gameplayCaseIds
        .filter(
          (id) =>
            !id.startsWith("anvil-") &&
            (id === "drop-item" || !id.startsWith("drop-")) &&
            id !== "inventory-to-hotbar" &&
            id !== "offhand-close-cursor" &&
            id !== "command-execute-completion" &&
            id !== "command-marker-completion" &&
            id !== "lab-table-then-chest" &&
            id !== "brewing-stand" &&
            id !== "brewing-quick-move" &&
            id !== "furnace-book-cook" &&
            id !== "smoker-book-cook" &&
            id !== "blast-furnace-book-cook" &&
            !isAuthoredInventoryCase(id),
        )
        .map((id) => (id === "offhand-ineligible-block" ? "offhand-block-place" : id))
    : [...gameplayCaseIds];
}

export interface GameplayEvent {
  id: string;
  run: string;
  phase: GameplayPhase;
  status: "ready" | "pass" | "fail" | "error";
  tick: number;
  group?: string;
  observed?: unknown;
  expected?: unknown;
  error?: string;
  projectileStartup?: Pick<
    IncomingProjectileObservation,
    "shooterId" | "playerBounds" | "collisionObstacles" | "clearancePlane" | "launches"
  >;
}

const isGameplayEventHeader = Schema.is(
  Schema.Struct({
    id: Schema.String,
    run: Schema.String,
    phase: Schema.Literals(["prepare", "start", "verify", "invalidate"]),
  }),
);

export function gameplayEvents(log: string): GameplayEvent[] {
  return log.split("\n").flatMap((line) => {
    const marker = line.indexOf(prefix);
    if (marker === -1) return [];
    try {
      const value: unknown = JSON.parse(line.slice(marker + prefix.length));
      return isGameplayEventHeader(value)
        ? // oxlint-disable-next-line typescript/no-unsafe-type-assertion -- the probe mod writes these events; only the header fields that route them are checked here
          [value as GameplayEvent]
        : [];
    } catch {
      return [];
    }
  });
}

export function minecartDismountHasClearance(observed: unknown): boolean {
  if (!isRecord(observed)) return false;
  const { fromStart, player, dismountPosition } = observed;
  const playerY = player && typeof player === "object" && "y" in player ? player.y : undefined;
  const cartY =
    dismountPosition && typeof dismountPosition === "object" && "y" in dismountPosition
      ? dismountPosition.y
      : undefined;
  if (
    typeof fromStart !== "number" ||
    !Number.isFinite(fromStart) ||
    typeof playerY !== "number" ||
    !Number.isFinite(playerY) ||
    typeof cartY !== "number" ||
    !Number.isFinite(cartY)
  )
    return false;

  // The probe builds rails over a floor at Y=250, ending 28 blocks from the spawn point.
  return (
    fromStart > 1.5 &&
    fromStart < 27.5 &&
    cartY >= 250 &&
    cartY <= 250.5 &&
    playerY >= 249.95 &&
    playerY <= cartY + 1.25
  );
}

export async function waitForGameplayEvent(
  id: GameplayCaseId,
  run: string,
  phase: GameplayPhase,
  log: () => Promise<string>,
  alive: () => boolean,
  timeoutMs = 20_000,
  pollMs = 250,
  expectedStatus: "pass" | "ready" | "fail" = phase === "verify" ? "pass" : "ready",
): Promise<GameplayEvent> {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    const event = gameplayEvents(await log()).find(
      (entry) => entry.id === id && entry.run === run && entry.phase === phase,
    );
    if (event) {
      if (event.status === "error" || (event.status === "fail" && expectedStatus !== "fail")) {
        throw new Error(
          `${id} ${phase} ${event.status}: ${event.error ?? JSON.stringify({ observed: event.observed, expected: event.expected })}`,
          { cause: event },
        );
      }
      if (event.status !== expectedStatus) {
        throw new Error(`${id} ${phase} returned unexpected status ${event.status}.`, {
          cause: event,
        });
      }
      return event;
    }
    if (!alive()) throw new Error(`A game process stopped during ${id} ${phase}.`);
    await Bun.sleep(pollMs);
  }
  throw new Error(`${id} ${phase} did not finish in ${timeoutMs / 1000}s.`);
}

type Ui = (args: string[]) => Promise<string>;

/**
 * Where driver screenshots go. Runs set it to their own artifact directory, so a fixed
 * screenshot name cannot collide with one a failed earlier run left behind.
 */
let screenshotDirectory = join(root, ".stackanvil", "integration");

async function uiKey(ui: Ui, key: string): Promise<void> {
  await ui(["ui", "key-hold", key, "80", "--client", "java"]);
}

/** The input service runs one request at a time, so overlapping inputs must share one timeline. */
async function uiTimeline(ui: Ui, events: readonly string[]): Promise<void> {
  await ui(["ui", "timeline", ...events, "--client", "java"]);
}

async function uiMouse(ui: Ui, button: "left" | "right", durationMs = 150): Promise<void> {
  await ui(["ui", "button-hold", button, String(durationMs), "--client", "java"]);
}

async function javaWindow(ui: Ui): Promise<{ width: number; height: number }> {
  const windows = parseJson(
    Schema.Array(
      Schema.Struct({ title: Schema.String, width: Schema.Finite, height: Schema.Finite }),
    ),
    await ui(["ui", "list"]),
  );
  const window = windows.find((entry) => /^minecraft\*?\s/iu.test(entry.title));
  if (!window) throw new Error("Java client window is unavailable.");
  return window;
}

/** The probe fixes GUI scale to two. A selected hotbar cell proves the world HUD is drawn. */
export async function waitForJavaWorldHud(
  ui: Ui,
  alive: () => boolean,
  timeoutMs = 20_000,
  pollMs = 100,
): Promise<void> {
  const window = await javaWindow(ui);
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    if (!alive()) throw new Error("A game process stopped before Java's world HUD became visible.");
    for (let slot = 0; slot < 9; slot++) {
      const samples = hotbarSelection(
        Math.floor(window.width / 2),
        Math.floor(window.height / 2),
        slot,
      );
      const pixels = await Promise.all(
        samples.map(async ({ x, y }) =>
          (
            await ui([
              "ui",
              "pixel",
              String((x * 2 + 0.5) / (window.width - 1)),
              String((y * 2 + 0.5) / (window.height - 1)),
              "--client",
              "java",
            ])
          )
            .trim()
            .split(/\s+/u)
            .map(Number),
        ),
      );
      if (
        pixels.every(
          (pixel, index) =>
            pixel.length === 3 &&
            pixel.every((channel, channelIndex) => {
              const expected = samples[index]?.rgb[channelIndex];
              return expected !== undefined && Math.abs(channel - expected) <= 2;
            }),
        )
      )
        return;
    }
    await Bun.sleep(pollMs);
  }
  throw new Error(`Java's world HUD did not become visible within ${timeoutMs / 1000}s.`);
}

async function javaDeathScreenVisible(ui: Ui): Promise<boolean> {
  const pixel = async (x: number, y: number) =>
    (await ui(["ui", "pixel", String(x), String(y), "--client", "java"]))
      .trim()
      .split(/\s+/u)
      .map(Number);
  const heading = await pixel(0.5, 0.275);
  const button = await pixel(0.5, 0.59);
  return (
    heading.length === 3 &&
    heading.every((channel) => channel >= 240) &&
    button.length === 3 &&
    button.every(Num.between({ minimum: 40, maximum: 130 })) &&
    spread(button) <= 4
  );
}

async function respawnJavaClient(ui: Ui): Promise<void> {
  if (!(await javaDeathScreenVisible(ui))) return;
  await ui(["ui", "click", "0.5", "0.59", "left", "--client", "java"]);
  for (let attempt = 0; attempt < 10; attempt++) {
    await Bun.sleep(500);
    if (!(await javaDeathScreenVisible(ui))) return;
  }
  throw new Error("Java client remained on the death screen after clicking Respawn.");
}

async function clickGui(
  ui: Ui,
  window: ContainerWindow,
  imageWidth: number,
  imageHeight: number,
  offsetX: number,
  offsetY: number,
  button: "left" | "right" = "left",
  doubleClick = false,
): Promise<void> {
  const [x, y] = containerPoint(window, imageWidth, imageHeight, offsetX, offsetY);
  await ui([
    "ui",
    doubleClick ? "double-click" : "click",
    String(x),
    String(y),
    button,
    "--client",
    "java",
  ]);
}

/** Shift-click a point. Shift and the click share one timeline because separate inputs never overlap. */
async function shiftClickAt(ui: Ui, x: number, y: number): Promise<void> {
  await ui(["ui", "move", String(x), String(y), "--client", "java"]);
  await uiTimeline(ui, [
    "0:press:Shift_L",
    "150:press:left",
    "230:release:left",
    "380:release:Shift_L",
  ]);
}

async function shiftClickGui(
  ui: Ui,
  window: ContainerWindow,
  imageWidth: number,
  imageHeight: number,
  offsetX: number,
  offsetY: number,
): Promise<void> {
  const [x, y] = containerPoint(window, imageWidth, imageHeight, offsetX, offsetY);
  await shiftClickAt(ui, x, y);
}

/**
 * A point in an authored native workstation panel, which opens beside its recipe book at
 * the selected UI scale. Offsets use native units from the window center; the first hotbar slot is at (3, 70).
 */
function nativePanelPoint(window: ContainerWindow, dx: number, dy: number): [number, number] {
  const scale = window.containerScale ?? nativeContainerScale(window);
  return [
    (window.width / 2 + dx * scale) / window.width,
    (window.height / 2 + dy * scale) / window.height,
  ];
}

function nativePanelClick(ui: Ui, window: ContainerWindow) {
  return (dx: number, dy: number, button: "left" | "right" = "left") => {
    const [x, y] = nativePanelPoint(window, dx, dy);
    return ui(["ui", "click", String(x), String(y), button, "--client", "java"]);
  };
}

async function craftSticks(ui: Ui, book: boolean): Promise<void> {
  const window = await openRecipePanel(ui, "crafting");
  const click = nativePanelClick(ui, window);
  const screenshot = (phase: string) =>
    ui([
      "ui",
      "screenshot",
      `crafting-${book ? "book" : "manual"}-${phase}`,
      "--client",
      "java",
      "--output-dir",
      screenshotDirectory,
    ]);
  await screenshot("open");
  if (book) {
    await click(-32, -93);
    await Bun.sleep(300);
    // Filter out the bamboo recipe before selecting the plank recipe.
    await click(-34, -56);
    await click(-110, -57);
    await ui(["ui", "type", "stick", "--client", "java"]);
    await Bun.sleep(500);
    await screenshot("filtered");
    await click(-147, -36);
    await Bun.sleep(350);
    await screenshot("selected");
  } else {
    await click(3, 70);
    await Bun.sleep(500);
    await screenshot("picked");
    await click(25, -58, "right");
    await Bun.sleep(500);
    await click(25, -40, "right");
    await Bun.sleep(300);
    await screenshot("grid");
  }
  await click(122, -38);
  await Bun.sleep(350);
  await screenshot("output");
  await click(21, 70);
  await Bun.sleep(350);
  await uiKey(ui, "Escape");
}

async function craftSticksInBulk(
  ui: Ui,
  splitStack: boolean,
  capture?: (phase: string) => Promise<void>,
): Promise<void> {
  const window = await openRecipePanel(ui, "crafting");
  const click = nativePanelClick(ui, window);
  if (splitStack) {
    // Split 34 planks into two equal inputs. The seventeenth craft needs another output stack.
    await click(3, 70, "right");
    await Bun.sleep(250);
    await click(25, -58);
    await Bun.sleep(250);
    await click(3, 70);
    await Bun.sleep(250);
    await click(25, -40);
  } else {
    await click(3, 70);
    for (const dy of [-58, -40]) {
      for (let count = 0; count < 4; count++) {
        await click(25, dy, "right");
        await Bun.sleep(150);
      }
    }
  }
  await Bun.sleep(350);
  await capture?.("grid");
  await shiftClickAt(ui, ...nativePanelPoint(window, 122, -38));
  await Bun.sleep(500);
  await capture?.("output");
  await uiKey(ui, "Escape");
}

async function rejectIneligibleOffhandBlock(
  ui: Ui,
  alive: () => boolean,
  capture?: (phase: string) => Promise<void>,
): Promise<void> {
  const window = await javaWindow(ui);
  // Sample the offhand and first hotbar slot in the authored inventory, then its frame.
  const slots = [
    [70, -18],
    [75, -13],
    [80, -8],
    [-2, 65],
    [3, 70],
    [-2, 74], // Stay clear of the count overlay. The server checks the exact stack size.
    [-7, 76],
    [157, 76],
    [157, 0],
  ] as const;
  const readSlots = async () => {
    const pixels = await Promise.all(
      slots.map(async ([dx, dy]) => {
        const [x, y] = nativePanelPoint(window, dx, dy);
        return (await ui(["ui", "pixel", String(x), String(y), "--client", "java"]))
          .trim()
          .split(/\s+/u)
          .map(Number);
      }),
    );
    if (
      !pixels
        .slice(6)
        .every(
          (pixel) => pixel.length === 3 && pixel.every((channel) => Math.abs(channel - 198) <= 2),
        )
    )
      return null;
    return pixels.slice(0, 6);
  };

  let baseline: number[][] | undefined;
  await uiKey(ui, "e");
  try {
    await waitForPanel(async () => {
      const pixels = await readSlots();
      if (
        !pixels ||
        !pixels.slice(0, 3).every((pixel) => pixel.length === 3 && spread(pixel) <= 2) ||
        !pixels.slice(3).some((pixel) => pixel.length === 3 && spread(pixel) > 15)
      )
        return false;
      baseline = pixels;
      return true;
    }, "Java did not render the fixture's mainhand dirt and empty offhand in its inventory.");
    await capture?.("before-swap");
  } finally {
    await uiKey(ui, "Escape");
  }
  await waitForJavaWorldHud(ui, alive);
  await uiKey(ui, "f");
  await uiKey(ui, "e");
  try {
    await waitForPanel(async () => {
      const pixels = await readSlots();
      if (!pixels) return false;
      return pixels.every(
        (pixel, index) =>
          pixel.length === 3 &&
          pixel.every((channel, component) => {
            const expected = baseline?.[index]?.[component];
            return expected !== undefined && Math.abs(channel - expected) <= 2;
          }),
      );
    }, "Java retained a ghost offhand item or lost its mainhand after the rejected swap.");
  } finally {
    try {
      await capture?.("after-swap");
    } finally {
      await uiKey(ui, "Escape");
    }
  }
}

async function openChest(ui: Ui, sneak = false): Promise<ContainerWindow> {
  const window = await javaWindow(ui);
  if (sneak) {
    await uiTimeline(ui, [
      "0:press:Shift_L",
      "200:press:right",
      "350:release:right",
      "1000:release:Shift_L",
    ]);
  } else {
    await uiMouse(ui, "right");
  }
  await Bun.sleep(500);
  const viewport = await chestViewport(window, async (x, y) =>
    (await ui(["ui", "pixel", String(x), String(y), "--client", "java"]))
      .trim()
      .split(/\s+/u)
      .map(Number),
  );
  if (!viewport) {
    throw new Error("The Java chest screen did not open after right click.");
  }
  return viewport;
}

async function chestTransfer(ui: Ui, sneak = false, slots: readonly number[] = [0]): Promise<void> {
  const window = await openChest(ui, sneak);
  for (const slot of slots) {
    await shiftClickGui(ui, window, 176, 168, 17 + slot * 18, 27);
  }
  await Bun.sleep(500);
  await uiKey(ui, "Escape");
}

async function chestPickupAll(ui: Ui, id: GameplayCaseId): Promise<void> {
  const window = await openChest(ui);
  await clickGui(ui, window, 176, 168, 17, 27, "left", true);
  await Bun.sleep(600);
  await ui([
    "ui",
    "screenshot",
    `${id}-collected`,
    "--client",
    "java",
    "--output-dir",
    screenshotDirectory,
  ]);
  await clickGui(ui, window, 176, 168, 17, 150);
  await Bun.sleep(500);
  await uiKey(ui, "Escape");
}

async function furnaceQuickMove(ui: Ui): Promise<void> {
  await uiMouse(ui, "right");
  await Bun.sleep(500);
  const window = await javaWindow(ui);
  await shiftClickAt(ui, ...nativePanelPoint(window, 3, 70));
  await Bun.sleep(500);
  await uiKey(ui, "Escape");
}

async function nativePanelVisible(ui: Ui, window: ContainerWindow): Promise<boolean> {
  const pixels = await Promise.all(
    // Sample the frame away from the top-right toast and the item slots.
    (
      [
        [-7, 76],
        [157, 76],
        [157, 0],
        [-7, -78],
      ] as const
    ).map(async ([dx, dy]) => {
      const [x, y] = nativePanelPoint(window, dx, dy);
      return (await ui(["ui", "pixel", String(x), String(y), "--client", "java"]))
        .trim()
        .split(/\s+/u)
        .map(Number);
    }),
  );
  return pixels.every(
    (pixel) => pixel.length === 3 && pixel.every((channel) => Math.abs(channel - 198) <= 2),
  );
}

async function openRecipePanel(ui: Ui, kind: "crafting" | "cooking"): Promise<ContainerWindow> {
  const window = await javaWindow(ui);
  // The authored recipe panel opens at UI scale 1 with its recipe book beside it. Offsets are
  // pixels from the window center, measured on the 854x480 Java window.
  let open = false;
  for (let attempt = 0; attempt < 8 && !open; attempt++) {
    await uiMouse(ui, "right");
    await Bun.sleep(500);
    open = await nativePanelVisible(ui, window);
  }
  if (!open) throw new Error(`The ${kind} panel did not open after right click.`);
  return window;
}

async function cookFromBook(ui: Ui, id: GameplayCaseId): Promise<void> {
  await uiKey(ui, "2");
  const window = await openRecipePanel(ui, "cooking");
  const click = async (dx: number, dy: number) => {
    const [x, y] = nativePanelPoint(window, dx, dy);
    await ui(["ui", "click", String(x), String(y), "left", "--client", "java"]);
  };
  const screenshot = (phase: string) =>
    ui([
      "ui",
      "screenshot",
      `${id}-${phase}`,
      "--client",
      "java",
      "--output-dir",
      screenshotDirectory,
    ]);
  await screenshot("open");
  // The book opens on a category tab; its search field shows only on the search tab.
  await click(-32, -93);
  await Bun.sleep(300);
  await click(-110, -57);
  await ui([
    "ui",
    "type",
    id === "blast-furnace-book-cook" ? "netherite scrap" : "steak",
    "--client",
    "java",
  ]);
  await Bun.sleep(500);
  await screenshot("filtered");
  await click(-147, -36);
  await Bun.sleep(1500);
  await screenshot("progress");
  await Bun.sleep(11_000);
  await screenshot("complete");
  await shiftClickAt(ui, ...nativePanelPoint(window, 107, -41));
  await Bun.sleep(500);
  await screenshot("empty");
  await uiKey(ui, "Escape");
}

async function openBrewingStand(ui: Ui): Promise<ContainerWindow> {
  const window = await javaWindow(ui);
  const native = { ...window, containerScale: nativeContainerScale(window) };
  await uiKey(ui, "2");
  let opened = false;
  for (let attempt = 0; attempt < 8 && !opened; attempt++) {
    await uiMouse(ui, "right");
    await Bun.sleep(500);
    const pixels = await Promise.all(
      (
        [
          [5, 15],
          [170, 15],
          [5, 161],
          [170, 161],
        ] as const
      ).map(async ([x, y]) => {
        const point = containerPoint(native, 176, 166, x, y);
        return (await ui(["ui", "pixel", String(point[0]), String(point[1]), "--client", "java"]))
          .trim()
          .split(/\s+/u)
          .map(Number);
      }),
    );
    opened = pixels.every(
      (pixel) => pixel.length === 3 && pixel.every((channel) => Math.abs(channel - 198) <= 2),
    );
  }
  if (!opened) throw new Error("The authored brewing panel did not open after right click.");
  return native;
}

async function brewingStand(ui: Ui): Promise<void> {
  const native = await openBrewingStand(ui);
  const screenshot = (name: string) =>
    ui(["ui", "screenshot", name, "--client", "java", "--output-dir", screenshotDirectory]);
  await screenshot("brewing-before");
  await clickGui(ui, native, 176, 166, 16, 152);
  await Bun.sleep(200);
  await clickGui(ui, native, 176, 166, 88, 25);
  await Bun.sleep(1500);
  await screenshot("brewing-progress");
  await Bun.sleep(20_000);
  await screenshot("brewing-complete");
  for (const [x, y] of [
    [65, 59],
    [88, 66],
    [111, 59],
  ] as const) {
    await shiftClickGui(ui, native, 176, 166, x, y);
    await Bun.sleep(200);
  }
  await screenshot("brewing-empty");
  await uiKey(ui, "Escape");
}

/** Shift-click a potion, blaze powder and nether wart from hotbar slots 0, 1 and 2 into the stand. */
async function brewingQuickMove(ui: Ui): Promise<void> {
  const native = await openBrewingStand(ui);
  for (const slot of [0, 1, 2]) {
    await shiftClickGui(ui, native, 176, 166, 16 + slot * 18, 152);
    await Bun.sleep(400);
  }
  await ui([
    "ui",
    "screenshot",
    "brewing-quick-move",
    "--client",
    "java",
    "--output-dir",
    screenshotDirectory,
  ]);
  await uiKey(ui, "Escape");
}

async function waitForPanel(check: () => Promise<boolean>, failure: string): Promise<void> {
  for (let attempt = 0; attempt < 40; attempt++) {
    await Bun.sleep(250);
    if (await check()) return;
  }
  throw new Error(failure);
}

async function creativeSelect(
  ui: Ui,
  mainInventory = false,
  itemName: string | null = "nether star",
): Promise<void> {
  const window = await javaWindow(ui);
  // The authored creative panel opens at UI scale 1 once Bedrock acknowledges the inventory open.
  // Offsets are pixels from the window center, measured on the 854x480 Java window.
  const shows = async (points: readonly (readonly [number, number])[], value: number) => {
    const pixels = await Promise.all(
      points.map(async ([dx, dy]) => {
        const [x, y] = nativePanelPoint(window, dx, dy);
        return (await ui(["ui", "pixel", String(x), String(y), "--client", "java"]))
          .trim()
          .split(/\s+/u)
          .map(Number);
      }),
    );
    return pixels.every(
      (pixel) => pixel.length === 3 && pixel.every((channel) => Math.abs(channel - value) <= 2),
    );
  };
  const click = async (dx: number, dy: number) => {
    const [x, y] = nativePanelPoint(window, dx, dy);
    await ui(["ui", "click", String(x), String(y), "left", "--client", "java"]);
  };
  // The recipe-book layout draws a center fold between the catalog and the player inventory.
  const recipeBookLayout = () =>
    shows(
      [
        [-15, 0],
        [-15, 60],
      ],
      96,
    );
  await uiKey(ui, "e");
  await waitForPanel(
    () =>
      shows(
        [
          [-120, -75],
          [-120, 77],
          [-159, 10],
          [158, 10],
        ],
        198,
      ),
    "The authored creative panel did not open after the inventory key.",
  );
  // Native keeps the chosen layout between openings. Only the recipe-book layout shows the main
  // inventory, and only the creative layout shows the hotbar under the catalog.
  if ((await recipeBookLayout()) !== mainInventory) {
    await click(mainInventory ? 84 : 57, -94);
    await waitForPanel(
      async () => (await recipeBookLayout()) === mainInventory,
      "The creative layout toggle did not change the layout.",
    );
  }
  // Without an item name, the slot click picks up the stack the slot already holds.
  if (itemName !== null) {
    await click(mainInventory ? -97 : -77, -57);
    await ui(["ui", "key", "Control+a", "--client", "java"]);
    await ui(["ui", "type", itemName, "--client", "java"]);
    await Bun.sleep(500);
    await click(-148, -36);
    await Bun.sleep(250);
  }
  if (mainInventory) await click(3, 12);
  else await click(-72, 91);
  await Bun.sleep(250);
  await uiKey(ui, "Escape");
}

async function driveGameplay(
  id: Exclude<GameplayCaseId, "realtime-course">,
  ui: Ui,
  alive: () => boolean,
  start?: () => Promise<void>,
  capture?: (phase: string) => Promise<void>,
): Promise<void> {
  switch (id) {
    case "pearl-wind-charge": {
      // Native refuses a second air use within 200 ms of the first, even after a slot change.
      await uiTimeline(ui, [
        "0:press:right",
        "50:release:right",
        "100:press:2",
        "140:release:2",
        "270:press:right",
        "320:release:right",
      ]);
      await Bun.sleep(5000);
      return;
    }
    case "pearl-wind-charge-moving": {
      await uiTimeline(ui, [
        "0:press:w",
        // Native refuses a second air use within 200 ms of the first, even after a slot change.
        "200:press:right",
        "250:release:right",
        "300:press:2",
        "340:release:2",
        "470:press:right",
        "520:release:right",
        "1200:release:w",
      ]);
      await Bun.sleep(5000);
      return;
    }
    case "eat-moving-repeat":
    case "eat-moving-last": {
      const duration = id === "eat-moving-last" ? 3500 : 8000;
      await uiTimeline(ui, [
        "0:press:right",
        "0:press:w",
        `${duration}:release:w`,
        `${duration}:release:right`,
      ]);
      await Bun.sleep(1000);
      return;
    }
    case "fishing-early-reel":
    case "fishing-entity-reel": {
      await uiMouse(ui, "right", 120);
      await Bun.sleep(id === "fishing-early-reel" ? 250 : 2500);
      await uiMouse(ui, "right", 120);
      await Bun.sleep(2500);
      return;
    }
    case "bow-release":
    case "bow-no-ammo":
    case "bow-water-release":
    case "bow-hit":
    case "bow-infinity":
    case "bow-infinity-no-ammo":
    case "bow-knockback-release": {
      await uiMouse(ui, "right", 1300);
      await Bun.sleep(300);
      return;
    }
    case "bow-short-release": {
      await uiMouse(ui, "right", 250);
      await Bun.sleep(300);
      return;
    }
    case "bow-server-slot-use":
    case "crossbow-server-slot-use": {
      await uiMouse(ui, "right", 500);
      await Bun.sleep(350);
      await uiMouse(ui, "right");
      await Bun.sleep(300);
      return;
    }
    case "bow-cancel":
    case "crossbow-cancel":
    case "bow-knockback-cancel":
    case "crossbow-knockback-cancel": {
      await uiTimeline(ui, ["0:press:right", "500:press:2", "580:release:2", "1300:release:right"]);
      await Bun.sleep(300);
      return;
    }
    case "crossbow-load":
    case "crossbow-no-ammo":
    case "crossbow-retain":
    case "crossbow-fire":
    case "crossbow-hit":
    case "crossbow-multishot":
    case "crossbow-quick-charge-1":
    case "crossbow-quick-charge-2":
    case "crossbow-quick-charge-3":
    case "crossbow-piercing-0":
    case "crossbow-piercing-1":
    case "crossbow-piercing-4":
    case "crossbow-knockback-fire": {
      await uiMouse(ui, "right", 2000);
      await Bun.sleep(300);
      if (id === "crossbow-retain") {
        await uiKey(ui, "2");
        await Bun.sleep(350);
        await uiKey(ui, "1");
        await Bun.sleep(350);
      }
      if (id !== "crossbow-load" && id !== "crossbow-no-ammo") {
        await uiMouse(ui, "right");
        await Bun.sleep(id.startsWith("crossbow-piercing-") ? 1800 : 300);
      }
      return;
    }
    case "splash-potion-throw":
    case "lingering-potion-throw": {
      await uiMouse(ui, "right");
      await Bun.sleep(300);
      return;
    }
    case "splash-potion-speed":
    case "lingering-potion-slowness": {
      await uiMouse(ui, "right");
      await Bun.sleep(1800);
      return;
    }
    case "frame-tap":
    case "frame-break":
    case "creative-frame-break":
    case "frame-waterlog":
    case "frame-retrieve":
    case "glow-frame-retrieve": {
      if (id === "frame-waterlog" || id === "frame-retrieve" || id === "glow-frame-retrieve") {
        await uiMouse(ui, "right");
        await Bun.sleep(700);
        await capture?.("filled");
        if (!start) throw new Error("Missing frame check.");
        await start();
        if (id === "frame-waterlog") {
          await Bun.sleep(500);
          await capture?.("drained");
        }
      }
      await uiMouse(ui, "left", id === "frame-break" || id === "glow-frame-retrieve" ? 600 : 150);
      await Bun.sleep(600);
      await capture?.("punched");
      await ui(["ui", "key-hold", "w", "700", "--client", "java"]);
      await Bun.sleep(450);
      return;
    }
    case "fall-stone":
    case "fall-hay":
    case "fall-honey":
    case "fall-hay-high":
    case "fall-slime": {
      if (!start) throw new Error("The fall start event is unavailable.");
      await start();
      await Bun.sleep(2000);
      return;
    }
    case "powder-snow-sink":
    case "powder-snow-boots": {
      await Bun.sleep(1800);
      return;
    }
    case "water-forward":
    case "lava-forward": {
      await ui(["ui", "key-hold", "w", "1800", "--client", "java"]);
      return;
    }
    case "water-current":
    case "lava-current":
    case "bubble-column-up":
    case "bubble-column-down": {
      await Bun.sleep(1800);
      return;
    }
    case "fireball-hit":
    case "fireball-dodge":
    case "fireball-reflect":
    case "small-fireball-hit":
    case "small-fireball-dodge": {
      if (!start) throw new Error("The projectile start event is unavailable.");
      await start();
      if (id.endsWith("dodge")) await ui(["ui", "key-hold", "d", "650", "--client", "java"]);
      if (id === "fireball-reflect") {
        // Holding attack only swings once when the shot is initially outside reach.
        // Repeated real clicks cover its approach without predicting an attack packet.
        const until = performance.now() + 3500;
        do {
          await uiMouse(ui, "left", 40);
          await Bun.sleep(40);
        } while (performance.now() < until);
      }
      await Bun.sleep(5000);
      return;
    }
    case "creative-flight-ascend": {
      await uiKey(ui, "space");
      await Bun.sleep(100);
      await ui(["ui", "key-hold", "space", "1200", "--client", "java"]);
      await Bun.sleep(350);
      return;
    }
    case "movement-slide-honey": {
      await Bun.sleep(4200);
      return;
    }
    case "movement-jump-honey": {
      await ui(["ui", "key-hold", "space", "150", "--client", "java"]);
      await Bun.sleep(900);
      return;
    }
    case "movement-walk-honey":
    case "movement-web-berry":
    case "movement-berry-web": {
      await ui(["ui", "key-hold", "w", "1500", "--client", "java"]);
      await Bun.sleep(400);
      return;
    }
    case "movement-sprint-jump": {
      await uiTimeline(ui, [
        "0:press:Control_L",
        "30:press:w",
        "150:press:space",
        "1850:release:space",
        "1900:release:w",
        "1950:release:Control_L",
      ]);
      return;
    }
    case "movement-corner-place": {
      await uiTimeline(ui, ["0:press:right", "150:release:right"]);
      return;
    }
    case "movement-wind-jump":
    case "movement-wind-late": {
      await uiTimeline(ui, [
        "0:press:space",
        id === "movement-wind-jump" ? "0:press:right" : "110:press:right",
        "220:release:right",
        "250:release:space",
      ]);
      await Bun.sleep(1800);
      return;
    }
    case "movement-sprint-bridge": {
      await uiTimeline(ui, [
        "0:press:Control_L",
        "0:press:right",
        "140:press:w",
        "870:press:space",
        "1680:release:space",
        "1700:release:Control_L",
        "1740:release:w",
        "2300:release:right",
      ]);
      return;
    }
    case "movement-jump-bridge": {
      await uiTimeline(ui, [
        "0:press:right",
        "60:press:w",
        "940:press:space",
        "2190:release:space",
        "2300:release:w",
        "2350:release:right",
      ]);
      return;
    }
    case "movement-diagonal-sprint": {
      await uiTimeline(ui, [
        "0:press:Control_L",
        "30:press:w",
        "30:press:d",
        "1480:release:d",
        "1480:release:w",
        "1550:release:Control_L",
      ]);
      return;
    }
    case "movement-sprint-reset": {
      await uiTimeline(ui, [
        "0:press:Control_L",
        "30:press:w",
        "500:release:w",
        "620:press:w",
        "1000:release:w",
        "1120:press:w",
        "1670:release:w",
        "1670:release:Control_L",
      ]);
      return;
    }
    case "movement-air-knockback":
    case "movement-low-ceiling": {
      await uiTimeline(ui, [
        "0:press:w",
        "100:press:space",
        "1750:release:space",
        "1800:release:w",
      ]);
      return;
    }
    case "movement-left":
    case "movement-right": {
      await ui(["ui", "key-hold", id === "movement-left" ? "a" : "d", "500", "--client", "java"]);
      return;
    }
    case "block-break":
    case "creative-block-break":
    case "custom-block-break": {
      await uiMouse(ui, "left", 1200);
      return;
    }
    case "tnt-explosion": {
      await uiMouse(ui, "right");
      await Bun.sleep(6500);
      return;
    }
    case "water-flow": {
      await uiMouse(ui, "right");
      await Bun.sleep(2500);
      return;
    }
    case "block-place":
    case "custom-block-place":
    case "custom-entity-interact":
    case "offhand-block-place":
    case "equip-helmet":
    case "entity-name":
    case "map-hold": {
      await uiMouse(ui, "right");
      return;
    }
    case "offhand-ineligible-block": {
      await rejectIneligibleOffhandBlock(ui, alive, capture);
      return;
    }
    case "chest-authored-one-empty":
    case "chest-authored-one-merge": {
      if (!start) throw new Error("Authored inventory fixture needs its placement setup.");
      await uiMouse(ui, "right");
      await start();
      const viewport = await openChest(ui);
      await capture?.("open");
      // A hidden slot must not inherit generic pickup, then the authored slot moves one item.
      await clickGui(ui, viewport, 176, 168, 16, 29);
      await clickGui(ui, viewport, 176, 168, 16, 47);
      await Bun.sleep(500);
      await uiKey(ui, "Escape");
      return;
    }
    case "chest-transfer":
    case "custom-item-transfer": {
      await chestTransfer(ui);
      return;
    }
    case "chest-rapid-transfer": {
      await chestTransfer(ui, false, [0, 1]);
      return;
    }
    case "custom-item-ground": {
      for (let frame = 0; frame < 5; frame++) {
        await Bun.sleep(350);
        await capture?.(`ground-${frame}`);
      }
      return;
    }
    case "custom-item-drop": {
      const window = await openChest(ui);
      const [x, y] = containerPoint(window, 176, 168, 17, 150);
      await ui(["ui", "move", String(x), String(y), "--client", "java"]);
      // The drop key targets the slot hovered on the last rendered frame.
      await Bun.sleep(350);
      await uiKey(ui, "q");
      await Bun.sleep(300);
      await shiftClickGui(ui, window, 176, 168, 17, 27);
      await Bun.sleep(500);
      await capture?.("merged");
      await uiKey(ui, "Escape");
      await ui(["ui", "key-hold", "w", "900", "--client", "java"]);
      return;
    }
    case "custom-item-quick-move": {
      await chestTransfer(ui, false, [0, 2]);
      return;
    }
    case "custom-item-collect":
    case "chest-pickup-all": {
      await chestPickupAll(ui, id);
      return;
    }
    case "lab-table-then-chest": {
      await uiMouse(ui, "right");
      await Bun.sleep(750);
      await chestTransfer(ui);
      return;
    }
    case "chest-boat-transfer": {
      await chestTransfer(ui, true);
      return;
    }
    case "chest-minecart-transfer": {
      await chestTransfer(ui);
      return;
    }
    case "furnace-quick-move-log":
    case "furnace-quick-move-coal": {
      await furnaceQuickMove(ui);
      return;
    }
    case "furnace-book-cook":
    case "smoker-book-cook":
    case "blast-furnace-book-cook": {
      await cookFromBook(ui, id);
      return;
    }
    case "brewing-stand": {
      await brewingStand(ui);
      return;
    }
    case "brewing-quick-move": {
      await brewingQuickMove(ui);
      return;
    }
    case "anvil-rename-stack":
    case "anvil-clear-name":
    case "anvil-repair-material": {
      await uiMouse(ui, "right");
      await Bun.sleep(650);
      const window = await javaWindow(ui);
      const click = nativePanelClick(ui, window);
      await capture?.("open");
      // The vanilla Java anvil shares the panel color but places the input elsewhere.
      for (const [dx, dy, shade] of [
        [-79, -8, 198],
        [-58, -27, 139],
      ] as const) {
        const [x, y] = nativePanelPoint(window, dx, dy);
        const rgb = (await ui(["ui", "pixel", String(x), String(y), "--client", "java"]))
          .trim()
          .split(/\s+/u)
          .map(Number);
        if (rgb.length !== 3 || !rgb.every((channel) => Math.abs(channel - shade) <= 2)) {
          throw new Error("The authored anvil screen did not open.");
        }
      }
      await click(-72, 66);
      await Bun.sleep(350);
      await click(-54, -28);
      await Bun.sleep(450);
      await capture?.("input");
      if (id === "anvil-repair-material") {
        await click(-54, 66);
        await Bun.sleep(350);
        await click(0, -28);
      } else {
        await click(25, -56);
        await uiKey(ui, "End");
        for (let i = 0; i < 3; i++) await uiKey(ui, "BackSpace");
        if (id === "anvil-rename-stack") await ui(["ui", "type", "note", "--client", "java"]);
      }
      await Bun.sleep(450);
      await capture?.("preview");
      await click(54, -28);
      await Bun.sleep(450);
      await capture?.("taken");
      await click(-72, 66);
      await Bun.sleep(400);
      await uiKey(ui, "Escape");
      return;
    }
    case "enchant-basic": {
      await uiMouse(ui, "right");
      await Bun.sleep(600);
      await ui([
        "ui",
        "screenshot",
        "enchant-open",
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      const viewport = await javaWindow(ui);
      const window = { ...viewport, containerScale: nativeContainerScale(viewport) };
      await clickGui(ui, window, 176, 166, 16, 150);
      await Bun.sleep(500);
      await clickGui(ui, window, 176, 166, 23, 55);
      await Bun.sleep(500);
      await ui([
        "ui",
        "screenshot",
        "enchant-sword",
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      await clickGui(ui, window, 176, 166, 34, 150);
      await Bun.sleep(500);
      await clickGui(ui, window, 176, 166, 43, 55);
      await Bun.sleep(800);
      await ui([
        "ui",
        "screenshot",
        "enchant-material",
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      await clickGui(ui, window, 176, 166, 72, 23);
      await Bun.sleep(900);
      await ui([
        "ui",
        "screenshot",
        "enchant-chosen",
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      await clickGui(ui, window, 176, 166, 23, 55);
      await Bun.sleep(500);
      await clickGui(ui, window, 176, 166, 16, 150);
      await Bun.sleep(500);
      await clickGui(ui, window, 176, 166, 43, 55);
      await Bun.sleep(500);
      await clickGui(ui, window, 176, 166, 34, 150);
      await Bun.sleep(500);
      await uiKey(ui, "Escape");
      return;
    }
    case "crafting-manual-sticks": {
      await craftSticks(ui, false);
      return;
    }
    case "crafting-bulk-sticks":
    case "crafting-multistack-sticks": {
      await craftSticksInBulk(ui, id === "crafting-multistack-sticks", capture);
      return;
    }
    case "crafting-book-sticks": {
      await craftSticks(ui, true);
      return;
    }
    case "creative-select":
    case "creative-replace": {
      await creativeSelect(ui);
      return;
    }
    case "creative-replace-main": {
      await creativeSelect(ui, true);
      return;
    }
    case "creative-cursor-close": {
      await creativeSelect(ui, false, null);
      await Bun.sleep(800);
      return;
    }
    case "creative-replace-twice": {
      await creativeSelect(ui);
      await Bun.sleep(800);
      await creativeSelect(ui, false, "ender pearl");
      await Bun.sleep(800);
      return;
    }
    case "eat-golden-apple": {
      await uiMouse(ui, "right", 2300);
      return;
    }
    case "offhand-shield-use": {
      await uiMouse(ui, "right", 1000);
      return;
    }
    case "shield-projectile-baseline": {
      // The skeleton spawns after two seconds; capture its held bow before it starts shooting.
      await Bun.sleep(3500);
      await ui([
        "ui",
        "screenshot",
        `skeleton-held-bow-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      await Bun.sleep(7500);
      return;
    }
    case "native-actor-sweep": {
      // Capture the arena before the case ends, with the equipment variants in front of the camera.
      await Bun.sleep(5000);
      await ui([
        "ui",
        "screenshot",
        `native-actor-sweep-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      // Use the hotbar items, so the server creates the player-only actors: a fishing hook, lingering potion,
      // thrown trident and ender pearl. The pearl goes last because its teleport moves the camera.
      await Bun.sleep(1000);
      for (const [slot, hold, delay] of [
        ["1", 400, 1000],
        ["2", 400, 1000],
        ["3", 1500, 1500],
        ["4", 400, 2500],
      ] as const) {
        await uiKey(ui, slot);
        await Bun.sleep(300);
        await uiMouse(ui, "right", hold);
        await Bun.sleep(delay);
      }
      return;
    }
    case "native-boat-paddles": {
      // Row forward and capture the paddles at two points of the stroke.
      await Bun.sleep(1500);
      // Third person shows both paddles.
      await uiKey(ui, "F5");
      await Bun.sleep(300);
      const rowing = ui(["ui", "key-hold", "w", "3000", "--client", "java"]);
      for (let shot = 0; shot < 3; shot++) {
        await Bun.sleep(700);
        await ui([
          "ui",
          "screenshot",
          `native-boat-paddles-${Date.now()}`,
          "--client",
          "java",
          "--output-dir",
          screenshotDirectory,
        ]);
      }
      await rowing;
      await uiKey(ui, "F5");
      await uiKey(ui, "F5");
      return;
    }
    case "native-loyalty-trident": {
      // Throw the trident at the wall, then capture it returning with its rope.
      await Bun.sleep(1500);
      await uiMouse(ui, "right", 1500);
      for (let shot = 0; shot < 8; shot++) {
        await Bun.sleep(250);
        await ui([
          "ui",
          "screenshot",
          `native-loyalty-trident-${Date.now()}`,
          "--client",
          "java",
          "--output-dir",
          screenshotDirectory,
        ]);
      }
      return;
    }
    case "native-items": {
      // Capture the resting items, then the sand while it falls.
      await Bun.sleep(2000);
      await ui([
        "ui",
        "screenshot",
        `native-items-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      await Bun.sleep(800);
      for (let shot = 0; shot < 3; shot++) {
        await ui([
          "ui",
          "screenshot",
          `native-items-${Date.now()}`,
          "--client",
          "java",
          "--output-dir",
          screenshotDirectory,
        ]);
        await Bun.sleep(150);
      }
      return;
    }
    case "native-dragon-fireball": {
      // The dragon circles and strafes; capture while the camera follows a fireball.
      for (let shot = 0; shot < 24; shot++) {
        await Bun.sleep(3000);
        await ui([
          "ui",
          "screenshot",
          `native-dragon-fireball-${Date.now()}`,
          "--client",
          "java",
          "--output-dir",
          screenshotDirectory,
        ]);
      }
      return;
    }
    case "native-leash-knot": {
      // The pig is leashed to the player; using the fence in view ties the knot.
      await Bun.sleep(2500);
      await uiMouse(ui, "right", 300);
      await Bun.sleep(3000);
      await ui([
        "ui",
        "screenshot",
        `native-leash-knot-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      return;
    }
    case "native-boats": {
      // The dispensers place the boats after half a second; let them settle on the pool.
      await Bun.sleep(4000);
      await ui([
        "ui",
        "screenshot",
        `native-boats-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      return;
    }
    case "native-thrown-trident": {
      // The drowned throws every few seconds; several captures catch tridents in flight and stuck misses.
      await Bun.sleep(4000);
      for (let shot = 0; shot < 4; shot++) {
        await ui([
          "ui",
          "screenshot",
          `native-thrown-trident-${Date.now()}`,
          "--client",
          "java",
          "--output-dir",
          screenshotDirectory,
        ]);
        await Bun.sleep(1500);
      }
      return;
    }
    case "native-sleeping-villager": {
      // Give the villager time to claim the bed and lie down.
      await Bun.sleep(12_000);
      await ui([
        "ui",
        "screenshot",
        `native-sleeping-villager-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      return;
    }
    case "native-riders": {
      // Three riders sit on a chicken, a minecart and a boat in front of the camera.
      await Bun.sleep(3500);
      await ui([
        "ui",
        "screenshot",
        `native-riders-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      await Bun.sleep(1500);
      return;
    }
    case "native-horse-saddle": {
      // The probe tames the horse; using the selected saddle on it equips the saddle.
      await Bun.sleep(2500);
      await uiMouse(ui, "right", 300);
      await Bun.sleep(5000);
      await ui([
        "ui",
        "screenshot",
        `native-horse-saddle-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      return;
    }
    case "native-llama-carpet": {
      // The probe tames the llama; using the selected carpet on it equips the carpet.
      await Bun.sleep(2500);
      await uiMouse(ui, "right", 300);
      // Equipping the carpet makes the llama rear; wait until it stands again.
      await Bun.sleep(5000);
      await ui([
        "ui",
        "screenshot",
        `native-llama-carpet-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      return;
    }
    case "native-player-projectiles": {
      // Use each item in the hotbar so the server creates a fishing hook, lingering potion, thrown trident and
      // ender pearl. The pearl goes last because its teleport moves the camera.
      await Bun.sleep(1500);
      for (const [slot, hold, delay] of [
        ["1", 400, 1000],
        ["2", 400, 1000],
        ["3", 1500, 1500],
        ["4", 400, 2500],
      ] as const) {
        await uiKey(ui, slot);
        await Bun.sleep(300);
        await uiMouse(ui, "right", hold);
        await Bun.sleep(delay);
      }
      await ui([
        "ui",
        "screenshot",
        `native-player-projectiles-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      return;
    }
    case "native-tropical-fish": {
      // The named tropical fish variants lie in a row in front of the camera.
      await Bun.sleep(3500);
      await ui([
        "ui",
        "screenshot",
        `native-tropical-fish-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      await Bun.sleep(1500);
      return;
    }
    case "native-horse-armor": {
      // Six horses stand side-on in a row, one per horse armor material.
      await Bun.sleep(3500);
      await ui([
        "ui",
        "screenshot",
        `native-horse-armor-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      await Bun.sleep(1500);
      return;
    }
    case "native-equipment-variants": {
      // The fixtures stand side-on; capture their armor and carpet before the case ends.
      await Bun.sleep(3500);
      await ui([
        "ui",
        "screenshot",
        `native-equipment-variants-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      await Bun.sleep(1500);
      return;
    }
    case "armored-zombie-render": {
      // The client log and this screenshot show how the armored zombie renders.
      await Bun.sleep(3000);
      await ui([
        "ui",
        "screenshot",
        `armored-zombie-${Date.now()}`,
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      return;
    }
    case "shield-projectile-block": {
      await uiMouse(ui, "right", 9500);
      return;
    }
    case "offhand-elytra-rocket":
    case "mainhand-elytra-rocket": {
      await uiKey(ui, "e");
      await Bun.sleep(300);
      await ui([
        "ui",
        "screenshot",
        "elytra-equipped-before-flight",
        "--client",
        "java",
        "--output-dir",
        screenshotDirectory,
      ]);
      await uiKey(ui, "Escape");
      if (!start) throw new Error("The elytra flight start event is unavailable.");
      await start();
      await Bun.sleep(700);
      await uiKey(ui, "space");
      await Bun.sleep(350);
      await uiMouse(ui, "right");
      await Bun.sleep(450);
      return;
    }
    case "boat-forward": {
      await ui(["ui", "key-hold", "w", "1800", "--client", "java"]);
      return;
    }
    case "minecart-dismount": {
      await Bun.sleep(1800);
      await uiKey(ui, "Shift_L");
      await Bun.sleep(650);
      return;
    }
    case "equip-offhand": {
      await uiKey(ui, "f");
      return;
    }
    case "inventory-to-hotbar":
    case "drop-transfer":
    case "drop-custom-transfer":
    case "offhand-remove":
    case "offhand-close-cursor": {
      const transfer = id === "drop-transfer" || id === "drop-custom-transfer";
      if (transfer) await uiKey(ui, "q");
      await uiKey(ui, "e");
      try {
        let window: ContainerWindow = await javaWindow(ui);
        let native: ContainerWindow | undefined;
        await waitForPanel(async () => {
          for (const containerScale of containerScales(window)) {
            const panel = { ...window, containerScale };
            if (await nativePanelVisible(ui, panel)) {
              native = panel;
              return true;
            }
          }
          const java = await javaInventoryViewport(window, async (x, y) =>
            (await ui(["ui", "pixel", String(x), String(y), "--client", "java"]))
              .trim()
              .split(/\s+/u)
              .map(Number),
          );
          if (!java) return false;
          window = java;
          return true;
        }, "The player inventory did not open.");
        const click = nativePanelClick(ui, native ?? window);
        const main = () => (native ? click(3, 12) : clickGui(ui, window, 176, 166, 16, 92));
        const hotbar = () => (native ? click(3, 70) : clickGui(ui, window, 176, 166, 16, 150));
        const offhand = () => (native ? click(75, -13) : clickGui(ui, window, 176, 166, 85, 70));
        if (id === "inventory-to-hotbar") await main();
        else if (transfer) await hotbar();
        else await offhand();
        await Bun.sleep(350);
        await capture?.("cursor");
        if (id === "offhand-close-cursor") {
          if (!start) throw new Error("Missing offhand cursor check.");
          await start();
        } else {
          if (id === "inventory-to-hotbar") await hotbar();
          else await main();
          await Bun.sleep(500);
        }
      } finally {
        await uiKey(ui, "Escape");
      }
      return;
    }
    case "drop-switch": {
      await uiTimeline(ui, [
        "0:press:q",
        "40:release:q",
        "50:press:2",
        "90:release:2",
        "100:press:q",
        "140:release:q",
      ]);
      return;
    }
    case "drop-place":
    case "drop-custom-place": {
      await uiKey(ui, "q");
      await uiMouse(ui, "right");
      return;
    }
    case "drop-repeat": {
      await uiTimeline(ui, ["0:press:q", "50:release:q", "100:press:q", "150:release:q"]);
      return;
    }
    case "drop-remainder": {
      await uiTimeline(ui, [
        "0:press:q",
        "60:release:q",
        "120:press:Control_L",
        "180:press:q",
        "240:release:q",
        "300:release:Control_L",
      ]);
      return;
    }
    case "drop-item":
    case "inventory-script-slot": {
      await uiKey(ui, "q");
      return;
    }
    case "entity-attack":
    case "custom-entity-attack": {
      await uiMouse(ui, "left");
      return;
    }
    case "command-time":
    case "command-denied": {
      await uiKey(ui, "slash");
      await ui(["ui", "type", "time set day", "--client", "java"]);
      await uiKey(ui, "Return");
      return;
    }
    case "command-marker-completion": {
      await uiKey(ui, "slash");
      await ui(["ui", "type", "time set day ne", "--client", "java"]);
      await uiKey(ui, "Tab");
      await uiKey(ui, "Return");
      return;
    }
    case "command-execute-completion":
    case "command-completion": {
      await uiKey(ui, "slash");
      const commandPrefix = id === "command-execute-completion" ? "execute run time se" : "time se";
      await ui(["ui", "type", commandPrefix, "--client", "java"]);
      await uiKey(ui, "Tab");
      await ui(["ui", "type", " day", "--client", "java"]);
      await uiKey(ui, "Return");
      return;
    }
    case "respawn":
    case "dimension-change": {
      await Bun.sleep(1500);
      return;
    }
    case "complex-world": {
      await ui(["ui", "key-hold", "w", "9000", "--client", "java"]);
    }
  }
}

type Feedback = ReturnType<typeof createCaptureUi>["feedback"];

export async function runGameplayCases(
  ids: readonly GameplayCaseId[],
  options: {
    server: ChildProcess;
    serverLog: string;
    clientAlive: () => boolean;
    ui: Ui;
    feedback?: Feedback;
    artifactDir: string;
    negativeControls?: boolean;
    /** The native Bedrock client draws the cases; skip the Java respawn and HUD checks. */
    nativeClient?: boolean;
    connectionError?: () => Promise<string | undefined>;
    inspectClient?:
      | ((id: GameplayCaseId, log: () => Promise<string>, event: GameplayEvent) => Promise<void>)
      | undefined;
  },
): Promise<void> {
  screenshotDirectory = options.artifactDir;
  const results: {
    id: GameplayCaseId;
    status: "pass" | "fail" | "skip";
    observed?: unknown;
    error?: string;
    cause?: unknown;
    screenshots: string[];
    negativeControl?: GameplayEvent | undefined;
    feedback?: Awaited<ReturnType<Feedback>> | undefined;
  }[] = [];
  const serverAlive = () => {
    if (!options.server.pid) return false;
    try {
      process.kill(options.server.pid, 0);
      return true;
    } catch {
      return false;
    }
  };
  for (const [index, id] of ids.entries()) {
    const run = `${Date.now().toString(36)}${index.toString(36)}`;
    const logStart = (await readFile(options.serverLog, "utf8")).length;
    const log = async () => (await readFile(options.serverLog, "utf8")).slice(logStart);
    const alive = () => options.clientAlive() && serverAlive();
    const screenshots: string[] = [];
    const capture = async (phase: string) => {
      screenshots.push(
        await options.ui([
          "ui",
          "screenshot",
          `gameplay-${id}-${run}-${phase}`,
          "--client",
          "java",
          "--output-dir",
          options.artifactDir,
        ]),
      );
    };
    let stopped = false;
    try {
      const connectionError = await options.connectionError?.();
      if (connectionError) throw new Error(connectionError);
      if (!options.nativeClient) await respawnJavaClient(options.ui);
      options.server.stdin?.write(`scriptevent vbprobe:prepare ${id} ${run}\n`);
      await waitForGameplayEvent(id, run, "prepare", log, alive);
      if (options.nativeClient) await Bun.sleep(2000);
      else await waitForJavaWorldHud(options.ui, alive);
      // Cancellation cases leave another cell selected. Set the input precondition
      // explicitly after the world is visible, rather than treating that as loading.
      await uiKey(options.ui, "1");
      await capture("before");
      let feedback;
      if (id === "realtime-course") {
        if (!options.feedback) throw new Error("The course requires private feedback control.");
        feedback = await options.feedback(courseController(alive));
        print(`Feedback: ${JSON.stringify(feedback)}`);
      } else
        await driveGameplay(
          id,
          options.ui,
          alive,
          async () => {
            options.server.stdin?.write(`scriptevent vbprobe:start ${id} ${run}\n`);
            await waitForGameplayEvent(id, run, "start", log, alive, 30_000, 25);
          },
          capture,
        );
      if (!options.nativeClient && (id === "offhand-close-cursor" || id === "offhand-remove")) {
        await waitForJavaWorldHud(options.ui, alive);
      }
      await Bun.sleep(350);
      await capture("after");
      options.server.stdin?.write(`scriptevent vbprobe:verify ${id} ${run}\n`);
      const event = await waitForGameplayEvent(id, run, "verify", log, alive);
      if (id === "minecart-dismount" && !minecartDismountHasClearance(event.observed)) {
        throw new Error(
          `Minecart dismount left the rail or clipped below its floor: ${JSON.stringify(event.observed)}`,
        );
      }
      if (id === "custom-item-ground" && !(await groundItemsMatch(screenshots))) {
        throw new Error(
          "Expected a green token with a pink border on the left and plain paper on the right.",
        );
      }
      await options.inspectClient?.(id, log, event);
      let negativeControl: GameplayEvent | undefined;
      if (options.negativeControls && isOneOf(geyserNegativeControlIds, id)) {
        const controlStart = (await readFile(options.serverLog, "utf8")).length;
        const controlLog = async () =>
          (await readFile(options.serverLog, "utf8")).slice(controlStart);
        options.server.stdin?.write(`scriptevent vbprobe:invalidate ${id} ${run}\n`);
        await waitForGameplayEvent(id, run, "invalidate", controlLog, alive);
        options.server.stdin?.write(`scriptevent vbprobe:verify ${id} ${run}\n`);
        negativeControl = await waitForGameplayEvent(
          id,
          run,
          "verify",
          controlLog,
          alive,
          20_000,
          250,
          "fail",
        );
        print(`PASS negative control ${id}: verification rejected the corrupted fixture.`);
      }
      results.push({
        id,
        status: "pass",
        observed: event.observed,
        screenshots,
        negativeControl,
        feedback,
      });
      print(`PASS gameplay ${id}: ${JSON.stringify(event.observed)}`);
    } catch (error) {
      const connectionError = await options.connectionError?.();
      const message = connectionError ?? String(error);
      if (screenshots.length < 2 && !connectionError && alive()) {
        try {
          screenshots.push(
            await options.ui([
              "ui",
              "screenshot",
              `gameplay-${id}-${run}-after`,
              "--client",
              "java",
              "--output-dir",
              options.artifactDir,
            ]),
          );
        } catch {
          /* Preserve the original failure. */
        }
      }
      results.push({
        id,
        status: "fail",
        error: message,
        cause: error instanceof Error ? error.cause : undefined,
        screenshots,
      });
      printError(
        `FAIL gameplay ${id}: ${message}${screenshots.length > 0 ? ` Screenshots: ${screenshots.join(", ")}.` : ""}`,
      );
      stopped = !alive() || Boolean(connectionError);
    }
    if (stopped) {
      for (const pending of ids.slice(index + 1))
        results.push({
          id: pending,
          status: "skip",
          error: "The connection or a game process stopped before this case could run.",
          screenshots: [],
        });
    }
    await writeFile(
      join(options.artifactDir, "gameplay-results.json"),
      `${JSON.stringify(results, null, 2)}\n`,
    );
    if (stopped) break;
  }
  if (results.some((result) => result.status === "fail")) {
    const failed = results.filter((result) => result.status === "fail").length;
    const skipped = results.filter((result) => result.status === "skip").length;
    throw new Error(
      `${failed}/${results.length - skipped} attempted gameplay cases failed; ${skipped} skipped. Read ${join(options.artifactDir, "gameplay-results.json")}.`,
    );
  }
}

export async function installProbeGuiScale(instance: string): Promise<void> {
  const file = join(instance, "minecraft", "options.txt");
  let content = (await Bun.file(file).exists()) ? await Bun.file(file).text() : "";
  content = /^guiScale:.*$/mu.test(content)
    ? content.replace(/^guiScale:.*$/mu, "guiScale:2")
    : `${content}guiScale:2\n`;
  await Bun.write(file, content);
}
