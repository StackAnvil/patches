import { existsSync } from "node:fs";
import { copyFile, mkdir, readFile, writeFile } from "node:fs/promises";
import { dirname, join } from "node:path";
import { root } from "../model.ts";
import { installPrism } from "../prism.ts";
import { javaTarget } from "../client-artifacts.ts";
import { Record as EffectRecord, Schema } from "effect";
import { parseJson } from "../guards.ts";
import { installModpack, PackFileSchema, verifiedDownload, type PackFile } from "./modpack.ts";
import { print, printError } from "../output.ts";

/** Opaque hotbar_selection pixels in Java's GUI coordinates, at scale two in gameplay probes. */
export function hotbarSelection(width: number, height: number, slot: number) {
  const x = Math.floor(width / 2) - 92 + slot * 20;
  const y = height - 23;
  return [
    { x: x + 3, y: y + 1, rgb: [246, 246, 246] },
    { x: x + 3, y: y + 2, rgb: [161, 178, 157] },
    { x: x + 1, y: y + 7, rgb: [213, 232, 208] },
  ];
}

export type GraphicsProfile = "plain" | "optimized" | "shaders";
export const integrationPrismNames: Record<GraphicsProfile, string> = {
  plain: `StackAnvil Integration ${javaTarget.minecraft}`,
  optimized: `Fabulously Optimized StackAnvil Integration ${javaTarget.minecraft}`,
  shaders: `Fabulously Optimized Shaders StackAnvil Integration ${javaTarget.minecraft}`,
};

const GraphicsLockSchema = Schema.Struct({
  minecraft: Schema.String,
  replacements: Schema.Record(Schema.String, PackFileSchema),
  shader: Schema.Struct({
    filename: Schema.String,
    downloads: Schema.String.pipe(Schema.Array, Schema.mutable),
    sha512: Schema.String,
    options: Schema.Record(Schema.String, Schema.String),
  }),
});
interface GraphicsLock {
  minecraft: string;
  replacements: Record<string, PackFile>;
  shader: {
    filename: string;
    downloads: string[];
    sha512: string;
    options: Record<string, string>;
  };
}
const MinecraftComponentsSchema = Schema.Struct({
  components: Schema.Array(Schema.Struct({ uid: Schema.String, version: Schema.String })),
});

export async function readGraphicsLock(): Promise<GraphicsLock> {
  const lock: GraphicsLock = parseJson(
    GraphicsLockSchema,
    await readFile(join(root, "integration/modpacks/bedrock-shaders.json"), "utf8"),
  );
  if (
    !/^[A-Za-z0-9_.+-]+\.zip$/u.test(lock.shader.filename) ||
    !/^[a-f0-9]{128}$/u.test(lock.shader.sha512)
  ) {
    throw new Error("Invalid Bedrock shader lock file.");
  }
  return lock;
}

/** Preserve unrelated Iris preferences while replacing every managed key, including duplicates. */
export function updateProperties(text: string, values: Readonly<Record<string, string>>): string {
  const lines = text.split(/\r?\n/u).filter((line) => {
    const key = /^\s*([^#!\s=:]+)\s*[=:]/u.exec(line)?.[1];
    return !key || !EffectRecord.has(values, key);
  });
  while (lines.at(-1) === "") lines.pop();
  return [
    ...lines,
    ...EffectRecord.toEntries(values).map(([key, value]) => `${key}=${value}`),
    "",
  ].join("\n");
}

export async function configureShaders(
  instance: string,
  shader?: GraphicsLock["shader"],
): Promise<void> {
  const game = join(instance, "minecraft");
  const config = join(game, "config");
  await mkdir(config, { recursive: true, mode: 0o700 });
  if (shader) {
    await mkdir(join(game, "shaderpacks"), { recursive: true, mode: 0o700 });
    await writeFile(
      join(game, "shaderpacks", `${shader.filename}.txt`),
      updateProperties("", shader.options),
      { mode: 0o600 },
    );
    await writeFile(
      join(config, "lambdynlights.toml"),
      'mode = "fancy"\n[light_sources]\nentities = true\nself = true\n',
      { mode: 0o600 },
    );
  }
  // Modpack Defaults can restore Iris preferences on the first launch. Set both copies.
  for (const path of [
    join(config, "iris.properties"),
    join(config, "modpack_defaults/config/iris.properties"),
  ]) {
    const previous = existsSync(path) ? await readFile(path, "utf8") : "";
    await mkdir(dirname(path), { recursive: true, mode: 0o700 });
    await writeFile(
      path,
      updateProperties(previous, {
        enableShaders: String(!!shader),
        shaderPack: shader?.filename ?? "",
        ...(shader ? { maxShadowRenderDistance: "12" } : {}),
      }),
      { mode: 0o600 },
    );
  }
  if (shader)
    await copyFile(
      join(config, "lambdynlights.toml"),
      join(config, "modpack_defaults/config/lambdynlights.toml"),
    );
}

export async function installGraphicsProfile(instance: string): Promise<void> {
  const lock = await readGraphicsLock();
  const pack = parseJson(
    MinecraftComponentsSchema,
    await readFile(join(instance, "mmc-pack.json"), "utf8"),
  );
  if (
    pack.components.find((component) => component.uid === "net.minecraft")?.version !==
    lock.minecraft
  ) {
    throw new Error(`The shader profile requires Minecraft ${lock.minecraft}.`);
  }
  const cached = join(root, ".stackanvil/integration/cache/shaders", lock.shader.sha512);
  await verifiedDownload(lock.shader.downloads, cached, lock.shader.sha512);
  await installModpack(instance, lock.replacements);
  const shaders = join(instance, "minecraft/shaderpacks");
  await mkdir(shaders, { recursive: true, mode: 0o700 });
  await copyFile(cached, join(shaders, lock.shader.filename));
  await configureShaders(instance, lock.shader);
  await writeFile(
    join(instance, ".stackanvil-graphics.json"),
    `${JSON.stringify(lock, null, 2)}\n`,
    { mode: 0o600 },
  );
}

export async function pixels(data: Buffer, thumbnail = false): Promise<Buffer> {
  const process = Bun.spawn(
    [
      "ffmpeg",
      "-v",
      "error",
      "-i",
      "pipe:0",
      "-frames:v",
      "1",
      ...(thumbnail ? ["-vf", "scale=160:90:flags=area"] : []),
      "-f",
      "rawvideo",
      "-pix_fmt",
      "rgba",
      "pipe:1",
    ],
    { stdin: data, stdout: "pipe", stderr: "ignore" },
  );
  const bytes = Buffer.from(await new Response(process.stdout).arrayBuffer());
  if ((await process.exited) !== 0 || bytes.length === 0)
    throw new Error("Cannot decode probe image.");
  return bytes;
}

// The front face is 2.5 blocks from the camera. Sample the center of each checkerboard
// square on the 160 by 90 thumbnail, clear of the block outline and crosshair.
export async function resourceBlockMatches(image: string, variant: "a" | "b"): Promise<boolean> {
  const frame = await pixels(await readFile(image), true);
  return [38, 44, 51, 57].every((y, row) =>
    [70, 76, 83, 89].every((x, column) => {
      const offset = (y * 160 + x) * 4;
      const red = frame.readUInt8(offset);
      const green = frame.readUInt8(offset + 1);
      const blue = frame.readUInt8(offset + 2);
      if ((row + column) % 2 === 0) return Math.max(red, green, blue) < 70;
      return variant === "a" ? Math.min(red, blue) > green + 75 : Math.min(green, blue) > red + 75;
    }),
  );
}

// The drops rotate independently. Check each side of the crosshair across the full sequence
// so an edge-on frame cannot hide the token's green center, pink border or the white paper.
export async function groundItemsMatch(screenshots: readonly string[]): Promise<boolean> {
  let token = false;
  let paper = false;
  for (const path of screenshots) {
    const frame = await pixels(await readFile(path), true);
    for (const left of [46, 86]) {
      let green = 0;
      let pink = 0;
      let white = 0;
      for (let y = 36; y < 52; y++) {
        for (let x = left; x < left + 28; x++) {
          const offset = (y * 160 + x) * 4;
          const r = frame.readUInt8(offset);
          const g = frame.readUInt8(offset + 1);
          const b = frame.readUInt8(offset + 2);
          if (Math.min(g, b) > r + 40) green++;
          if (Math.min(r, b) > g + 40) pink++;
          if (Math.min(r, g, b) > 130 && Math.max(r, g, b) - Math.min(r, g, b) < 25) white++;
        }
      }
      if (left === 46) token ||= green >= 4 && pink >= 2;
      else {
        if (green >= 4 && pink >= 2) return false;
        paper ||= white >= 4;
      }
    }
  }
  return token && paper;
}

// The top half of the probe cube changes from pink to cyan. Skip the crosshair and sky.
export async function displayVariantMatches(dir: string, profile: string) {
  async function tint(phase: string) {
    const frame = await pixels(await readFile(join(dir, `stock-${profile}-${phase}.png`)), true);
    let sum = 0;
    for (let y = 38; y < 43; y++)
      for (let x = 70; x < 77; x++) {
        const offset = (y * 160 + x) * 4;
        sum += frame.readUInt8(offset) - frame.readUInt8(offset + 1);
      }
    return sum / 35;
  }
  return (await tint("pink")) > 75 && (await tint("cyan")) < -75 && (await tint("attacked")) > 75;
}

// The emitter is one block to the right of the actor against the sky.
export async function burstVisible(dir: string, profile: string) {
  async function green(phase: string) {
    const frame = await pixels(await readFile(join(dir, `stock-${profile}-${phase}.png`)), true);
    let count = 0;
    for (let y = 30; y < 55; y++)
      for (let x = 99; x < 128; x++) {
        const offset = (y * 160 + x) * 4;
        if (
          frame.readUInt8(offset + 1) >
          Math.max(frame.readUInt8(offset), frame.readUInt8(offset + 2)) + 40
        )
          count++;
      }
    return count;
  }
  return (await green("burst")) - (await green("attacked")) >= 3;
}

// Average the same white concrete above and to the right of the torch in each frame.
// Red has the strongest response to warm light. Avoid the flame and the crosshair.
export async function sampleTorchWall(dir: string, profile: string) {
  async function red(phase: string) {
    const frame = await pixels(await readFile(join(dir, `lighting-${profile}-${phase}.png`)), true);
    let sum = 0;
    for (let y = 35; y < 39; y++)
      for (let x = 55; x < 60; x++) sum += frame.readUInt8((y * 160 + x) * 4);
    return Math.round(sum / 20);
  }
  return { initial: await red("midnight"), unlit: await red("unlit"), relit: await red("relit") };
}

// BedrockTerrainLightGpuTest records 1.26.60.5 Fancy white concrete at gamma 0.5.
// Use the same patch of floor at full light to remove the concrete texture and face tint.
const nativeLight = [
  [1, 33, 31, 29],
  [5, 101, 81, 60],
  [10, 194, 179, 148],
  [12, 234, 229, 219],
] as const;

export async function compareUniformLight(dir: string, profile: string) {
  async function floor(level: number) {
    const frame = await pixels(await readFile(join(dir, `uniform-${profile}-${level}.png`)), true);
    // Keep away from the crosshair, hands, tutorial and chat.
    function mean(channel: number) {
      let sum = 0;
      for (let y = 27; y < 43; y++)
        for (let x = 51; x < 70; x++) sum += frame.readUInt8((y * 160 + x) * 4 + channel);
      return sum / (16 * 19);
    }
    return [mean(0), mean(1), mean(2)] as const;
  }
  const full = await floor(15);
  if (full.some((value) => value < 100))
    throw new Error("The full-light reference floor is obscured.");
  let maximum = 0;
  const samples = [];
  for (const [level, ...expected] of nativeLight) {
    const frame = await floor(level);
    // The classic lightmap caps white at floor((0.96 + 0.03) * 255).
    const rgb = [];
    for (const channel of [0, 1, 2] as const) {
      const value = Math.round((frame[channel] * 252) / full[channel]);
      maximum = Math.max(maximum, Math.abs(expected[channel] - value));
      rgb.push(value);
    }
    samples.push({ level, rgb });
  }
  return { samples, maximum };
}

// A 35-degree crop of the default 70-degree view samples about 45% of each axis.
// Compare the world above the chat and hands. Dynamic lighting can shift all colors.
export async function zoomMatches(world: string, zoom: string): Promise<boolean> {
  const before = await pixels(await readFile(world), true);
  const after = await pixels(await readFile(zoom), true);
  let unchanged = 0;
  let cropped = 0;
  for (let y = 16; y < 54; y++) {
    for (let x = 12; x < 148; x++) {
      const index = (y * 160 + x) * 4;
      const source =
        (Math.floor(45 + (y + 0.5 - 45) * 0.45) * 160 + Math.floor(80 + (x + 0.5 - 80) * 0.45)) * 4;
      for (let c = 0; c < 3; c++) {
        const value = after.readUInt8(index + c);
        unchanged += Math.abs(value - before.readUInt8(index + c));
        cropped += Math.abs(value - before.readUInt8(source + c));
      }
    }
  }
  return cropped < unchanged;
}

export function graphicsFailures(
  clientLog: string,
  shaderFilename?: string,
  stockProfile?: GraphicsProfile,
): string[] {
  const failures: string[] = [];
  if (stockProfile) {
    const mods = new Set(Array.from(clientLog.matchAll(/^\s*- ([\w-]+) /gmu), (match) => match[1]));
    if (mods.has("viafabricplus") || mods.has("viafabricplus-bedrock"))
      failures.push("A stock run loaded ViaFabricPlus.");
    if (stockProfile === "plain" && mods.has("fabricloader"))
      failures.push("Plain stock Java loaded Fabric.");
    if (stockProfile !== "plain" && (!mods.has("sodium") || !mods.has("immediatelyfast")))
      failures.push("The optimized stock run needs both Sodium and ImmediatelyFast.");
  }
  if (
    /The resource pack (?:replaces terrain shaders|modifies shader include files)/u.test(clientLog)
  )
    failures.push("Sodium reported an incompatible shader override.");
  if (/Temporarily disabling (?:font atlas resizing|map atlas generation)\./u.test(clientLog))
    failures.push("ImmediatelyFast disabled an atlas optimization because of a resource pack.");
  if (
    /Failed to load resource packs|Failed to reload resource packs|Failed to apply server resource pack/u.test(
      clientLog,
    )
  )
    failures.push("Java failed to apply the resource pack.");
  if (
    /Skipping \w+ draw: no Iris shader mapping for pipeline viafabricplus-bedrock:/u.test(clientLog)
  ) {
    failures.push("Iris skipped a Bedrock draw because the pipeline had no shader mapping.");
  }
  if (clientLog.includes("unknown world sampler unit")) {
    failures.push("Iris could not bind a world shader texture.");
  }
  if (
    shaderFilename &&
    !clientLog.split(/\r?\n/u).some((line) => line.endsWith(`Using shaderpack: ${shaderFilename}`))
  ) {
    failures.push("Iris did not activate the pinned shader pack.");
  }
  if (/Missing program viafabricplus-bedrock:pipeline\//u.test(clientLog)) {
    failures.push(
      "Iris has no override for a Bedrock render pipeline; actor vertex formats can disagree.",
    );
  }
  if (
    /Failed to create shader rendering pipeline|Shader compilation failed|Failed to compile shader/u.test(
      clientLog,
    )
  ) {
    failures.push("The client failed to compile or activate its shader pipeline.");
  }
  return failures;
}

if (import.meta.main) {
  try {
    const instance = await installPrism(integrationPrismNames.shaders);
    await installGraphicsProfile(instance);
    print(`Prepared ${integrationPrismNames.shaders}: ${instance}`);
  } catch (error: unknown) {
    printError(error);
    process.exitCode = 1;
  }
}
