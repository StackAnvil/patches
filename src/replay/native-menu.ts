import { Number as Num, Schema } from "effect";
import { readFile, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { parseJson } from "../guards.ts";

/** Samples one RGB pixel at fractions of the native client's content area. */
type Pixel = (x: number, y: number) => Promise<number[]>;
type Press = () => Promise<void>;
type Wait = (milliseconds: number) => Promise<void>;

// Bedrock 1.26.60 draws its unfocused menu buttons in light grey: Play is 198 198 198 and the
// Servers tab's Add server is 208 209 212. Dialogs, artwork and scrolling rows never pass.
function menuButton(rgb: readonly number[]): boolean {
  return rgb.length === 3 && rgb.every(Num.between({ minimum: 190, maximum: 220 }));
}

// Some 1.26.60.5 title screens draw Play in green (33 131 6) instead. A dialog's dark backdrop
// dims it well below these bounds.
function titlePlayButton(rgb: readonly number[]): boolean {
  if (menuButton(rgb)) return true;
  const [red = 0, green = 0, blue = 0] = rgb;
  return rgb.length === 3 && red >= 20 && red <= 50 && green >= 115 && green <= 150 && blue <= 20;
}

/**
 * Startup promotions can cover the title screen. Escape closes a dialog, but on a clear title
 * screen it opens the exit prompt, so press it only while the Play button is hidden. A stray exit
 * prompt also hides Play, and the next Escape cancels it.
 */
export async function revealNativeTitle(pixel: Pixel, escape: Press, wait: Wait): Promise<void> {
  for (let attempt = 0; attempt < 6; attempt++) {
    if (titlePlayButton(await pixel(0.42, 0.5))) return;
    await escape();
    await wait(2000);
  }
  throw new Error("A dialog still covers the native title screen. Read native-title-blocked.png.");
}

/** Where the Servers tab's Add server button sits, as fractions of the content area. */
export interface NativeButton {
  x: number;
  y: number;
}

// Rows that cross blank button padding above or below the labels. At UI scale 2 the buttons
// cover 0.909 to 0.960 or, in another run, 0.916 to 0.965 of the content height, with labels and
// descenders from 0.925 to 0.951. The buttons sit at fixed UI units above the content bottom, so
// at scale 5 they would cover about 0.885 to 0.959 with labels from 0.908 to 0.94.
const bottomButtonRows = [0.92, 0.958, 0.895];

/**
 * The bottom row has Add server directly left of My servers. Their positions differ between
 * versions, runs and viewports: at 1280 x 720 the buttons spanned 0.553 to 0.740 and 0.748 to
 * 0.886 before 1.26.60.5, and 0.557 to 0.738 or 0.577 to 0.757 for Add server since. Scan each
 * row and accept only two adjacent button-wide runs, so a light thumbnail, a scrolling row or one
 * button alone does not count. Returns the center of Add server.
 */
async function findNativeAddServer(pixel: Pixel): Promise<NativeButton | undefined> {
  for (const y of bottomButtonRows) {
    // A coarse pass first. Each button is at least 0.13 wide and covers two of these samples.
    let coarse = 0;
    for (let x = 0.45; x < 0.95; x += 0.06) if (menuButton(await pixel(x, y))) coarse++;
    if (coarse < 4) continue;
    // The gap between the buttons is about 1% of the width, so step below it.
    const step = 0.005;
    const runs: [number, number][] = [];
    let start: number | undefined;
    for (let index = 0; index <= 116; index++) {
      const x = 0.4 + index * step;
      if (menuButton(await pixel(x, y))) start ??= x;
      else if (start !== undefined) {
        runs.push([start, x - step]);
        start = undefined;
      }
    }
    if (start !== undefined) runs.push([start, 0.98]);
    const wide = runs.filter(([from, to]) => to - from >= 0.08);
    for (let index = wide.length - 1; index > 0; index--) {
      const add = wide[index - 1];
      const servers = wide[index];
      if (add && servers && servers[0] - add[1] <= 0.03) return { x: (add[0] + add[1]) / 2, y };
    }
  }
  return undefined;
}

/** Featured servers fill the tab, so move focus down until both bottom buttons are visible. */
export async function scrollToNativeAddServer(
  pixel: Pixel,
  down: Press,
  wait: Wait,
): Promise<NativeButton> {
  for (let presses = 0; presses <= 60; presses++) {
    const button = await findNativeAddServer(pixel);
    if (button) return button;
    await down();
    await wait(150);
  }
  throw new Error(
    "The native Servers tab did not reach its Add server button. Read native-servers.png.",
  );
}

/**
 * A fresh profile asks whether to trust the loopback server about ten seconds after Add and play.
 * Its grey Trust and Join button sits above a green Don't Trust button. Loading screens, the title
 * screen and connection errors have no green at that position. Returns whether it accepted.
 */
export async function acceptNativeTrust(
  pixel: Pixel,
  accept: Press,
  wait: Wait,
  attempts = 40,
): Promise<boolean> {
  for (let attempt = 0; attempt < attempts; attempt++) {
    const [red = 0, green = 0, blue = 0] = await pixel(0.42, 0.686);
    if (green >= 100 && red <= 80 && blue <= 80 && menuButton(await pixel(0.42, 0.591))) {
      await accept();
      return true;
    }
    await wait(1000);
  }
  return false;
}

/** The server row that native recordings add through the menu. */
export const nativeRecordingServerName = "stackanvil-native-recording";

/**
 * Bedrock keeps every added server, and each recording binds a random loopback port. Once a port
 * repeats, Add and play stops at "A server with this address and port has already been added".
 * Drop earlier recording rows and number the remaining rows from 1 again.
 */
export function withoutNativeRecordingServers(list: string): string {
  const rows = list
    .split("\n")
    .filter((row) => row.trim() !== "")
    .filter((row) => row.split(":")[1] !== nativeRecordingServerName);
  return rows
    .map((row) => row.replace(/^\d+:/u, ""))
    .map((row, index) => `${index + 1}:${row}\n`)
    .join("");
}

/** Clean every user's server list in a private native profile. Missing lists are left alone. */
export async function removeNativeRecordingServers(prefix: string): Promise<void> {
  const users = join(prefix, "drive_c/users/steamuser/AppData/Roaming/Minecraft Bedrock/Users");
  for await (const path of new Bun.Glob("*/games/com.mojang/minecraftpe/external_servers.txt").scan(
    {
      cwd: users,
      followSymlinks: false,
    },
  )) {
    const file = join(users, path);
    const list = await readFile(file, "utf8");
    const cleaned = withoutNativeRecordingServers(list);
    if (cleaned !== list) await writeFile(file, cleaned, { mode: 0o600 });
  }
}

const WindowsSchema = Schema.Array(Schema.Struct({ title: Schema.String, height: Schema.Finite }));

/** Wine draws the window caption inside the surface under winewayland. */
const captionHeight = 26;

export interface NativeMenu {
  /** Runs one `capture ui` command against the Bedrock window and returns its output. */
  ui: (args: string[]) => Promise<string>;
  wait: Wait;
}

/**
 * Add a server from the 1.26.60 title screen, join it and accept its trust prompt. Positions are
 * fractions of the game's content area below the caption. Returns whether a trust prompt appeared.
 */
export async function joinNativeServer(
  menu: NativeMenu,
  server: { name: string; address: string; port: number },
): Promise<boolean> {
  // The window list covers every client on the display, so select the Bedrock window by title.
  const windows = parseJson(WindowsSchema, await menu.ui(["list"]));
  const height =
    windows.find((window) => /^minecraft(?: for windows| bedrock)?$/iu.test(window.title))
      ?.height ?? 0;
  if (height <= captionHeight) throw new Error("The native client window has no content area.");
  const y = (fraction: number) =>
    String((captionHeight + fraction * (height - captionHeight)) / height);
  // Bedrock under winewayland ignores a press on a control it has not seen the pointer hover first.
  const click = async (x: number, fraction: number) => {
    await menu.ui(["move", String(x), y(fraction)]);
    await menu.wait(400);
    await menu.ui(["mouse-hold", String(x), y(fraction), "left", "150"]);
  };
  const pixel = async (x: number, fraction: number) =>
    (await menu.ui(["pixel", String(x), y(fraction)])).trim().split(/\s+/u).map(Number);
  const screenshotOnFailure = (name: string) => async (cause: unknown) => {
    await menu.ui(["screenshot", name]);
    throw cause;
  };
  await revealNativeTitle(
    pixel,
    async () => {
      await menu.ui(["key", "Escape"]);
    },
    menu.wait,
  ).catch(screenshotOnFailure("native-title-blocked"));
  await click(0.5, 0.5);
  // The Play screen opens several seconds later and ignores input while it animates in.
  await menu.wait(12_000);
  await click(0.82, 0.11);
  await menu.wait(2500);
  await menu.ui(["move", "0.5", y(0.7)]);
  const addServer = await scrollToNativeAddServer(
    pixel,
    async () => {
      await menu.ui(["key", "Down"]);
    },
    menu.wait,
  ).catch(screenshotOnFailure("native-servers"));
  await click(addServer.x, addServer.y);
  await menu.wait(2000);
  for (const [row, value] of [
    [0.17, server.name],
    [0.31, server.address],
    [0.46, String(server.port)],
  ] as const) {
    await click(0.25, row);
    await menu.wait(250);
    await menu.ui(["key", "Control+a"]);
    await menu.wait(250);
    await menu.ui(["type", value]);
    await menu.wait(250);
  }
  await click(0.69, 0.57);
  const trusted = await acceptNativeTrust(pixel, () => click(0.5, 0.59), menu.wait);
  await menu.ui(["screenshot", "native-after-trust"]);
  return trusted;
}
