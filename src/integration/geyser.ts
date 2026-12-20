import { createHash } from "node:crypto";
import { cp, mkdir, readdir, rm, writeFile } from "node:fs/promises";
import { delimiter, join, resolve } from "node:path";
import { inflateSync } from "node:zlib";
import { decodeJson, isRecord } from "../guards.ts";
import { root } from "../model.ts";
import pins from "../../integration/geyser.json";
import { print, printError } from "../output.ts";
import { execFileAsync as execute } from "../process.ts";
import { zipEntries } from "../zip.ts";
import { Record } from "effect";

const source = join(root, "test-packs", "java-probe");
const cache = join(root, ".stackanvil", "integration", "geyser-build");
export const geyserBedrockVersion = pins.bedrock;
export const geyserCaseIds = [
  "custom-entity-attack",
  "custom-entity-interact",
  "custom-item-transfer",
  "custom-item-drop",
  "custom-item-ground",
  "custom-item-collect",
  "custom-item-quick-move",
  "custom-block-break",
  "custom-block-place",
  "complex-world",
] as const;
export const geyserNegativeControlIds = ["chest-transfer", ...geyserCaseIds] as const;

export function geyserEntityUpdatesMatch(id: string, observed: unknown, log: string): boolean {
  if (!isRecord(observed)) return false;
  const value = observed;
  const updates = [
    ...log.matchAll(
      /\[StackAnvil Geyser Probe\] entity=([0-9a-f-]{36}) phase=(\d+) health=([\d.]+)/gu,
    ),
  ].map((match) => ({ uuid: match[1], phase: Number(match[2]), health: Number(match[3]) }));
  if (id === "complex-world") {
    if (
      !Array.isArray(value["entityIds"]) ||
      value["entityIds"].length !== 24 ||
      new Set(value["entityIds"]).size !== 24
    )
      return false;
    return value["entityIds"].every(
      (uuid) =>
        new Set(updates.filter((update) => update.uuid === uuid).map((update) => update.phase))
          .size > 1,
    );
  }
  if (typeof value["uuid"] !== "string") return false;
  if (id === "custom-entity-attack") {
    const { health } = value;
    return (
      typeof health === "number" &&
      health < 20 &&
      updates.some(
        (update) => update.uuid === value["uuid"] && Math.abs(update.health * 20 - health) < 0.001,
      )
    );
  }
  return (
    id === "custom-entity-interact" &&
    value["phase"] === 1 &&
    updates.some((update) => update.uuid === value["uuid"] && update.phase === value["phase"])
  );
}

const texture = async (name: string) =>
  rgbaPixels(await Bun.file(join(source, "resource_pack", "textures", name)).bytes());

const pngSignature = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);

/**
 * Decodes an 8-bit RGBA, non-interlaced PNG, the format of the fixture textures. The converter re-encodes
 * textures, so the check compares pixels instead of file bytes. Other formats return undefined.
 */
export function rgbaPixels(bytes: Uint8Array): Uint8Array | undefined {
  const data = Buffer.from(bytes);
  if (!data.subarray(0, 8).equals(pngSignature)) return undefined;
  let width = 0;
  let height = 0;
  const compressed: Buffer[] = [];
  for (let offset = 8; offset + 8 <= data.length;) {
    const length = data.readUInt32BE(offset);
    const type = data.toString("latin1", offset + 4, offset + 8);
    const body = data.subarray(offset + 8, offset + 8 + length);
    if (type === "IHDR") {
      if (body[8] !== 8 || body[9] !== 6 || body[12] !== 0) return undefined;
      width = body.readUInt32BE(0);
      height = body.readUInt32BE(4);
    } else if (type === "IDAT") compressed.push(body);
    else if (type === "IEND") break;
    offset += length + 12;
  }
  const stride = width * 4;
  const rows = inflateSync(Buffer.concat(compressed));
  if (width === 0 || rows.length !== (stride + 1) * height) return undefined;
  const pixels = new Uint8Array(stride * height);
  for (let y = 0; y < height; y++) {
    const filter = rows[y * (stride + 1)];
    for (let x = 0; x < stride; x++) {
      const left = x >= 4 ? (pixels[y * stride + x - 4] ?? 0) : 0;
      const up = y > 0 ? (pixels[(y - 1) * stride + x] ?? 0) : 0;
      const upLeft = x >= 4 && y > 0 ? (pixels[(y - 1) * stride + x - 4] ?? 0) : 0;
      let predicted = 0;
      if (filter === 1) predicted = left;
      else if (filter === 2) predicted = up;
      else if (filter === 3) predicted = Math.floor((left + up) / 2);
      else if (filter === 4) {
        const estimate = left + up - upLeft;
        const toLeft = Math.abs(estimate - left);
        const toUp = Math.abs(estimate - up);
        const toUpLeft = Math.abs(estimate - upLeft);
        if (toLeft <= toUp && toLeft <= toUpLeft) predicted = left;
        else predicted = toUp <= toUpLeft ? up : upLeft;
      } else if (filter !== 0) return undefined;
      pixels[y * stride + x] = ((rows[y * (stride + 1) + 1 + x] ?? 0) + predicted) % 256;
    }
  }
  return pixels;
}

/** Fully transparent pixels match whatever color the encoder stored for them. */
function samePixels(actual: Uint8Array | undefined, expected: Uint8Array | undefined): boolean {
  if (!actual || !expected || actual.length !== expected.length) return false;
  for (let index = 0; index < actual.length; index += 4) {
    if (actual[index + 3] === 0 && expected[index + 3] === 0) continue;
    for (let channel = 0; channel < 4; channel++)
      if (actual[index + channel] !== expected[index + channel]) return false;
  }
  return true;
}

/**
 * Core converts the base stack and the custom block supplement into separate packs, so the item, entity,
 * and block textures can come from different archives.
 */
export async function convertedGeyserTexturesMatch(proxyHome: string): Promise<boolean> {
  const converted = join(proxyHome, "viabedrock", "server_packs", "converted");
  const [expectedItem, expectedEntity, expectedBlock] = await Promise.all([
    texture("items/probe_token.png"),
    texture("entity/probe.png"),
    texture("blocks/probe_block.png"),
  ]);
  let item = false;
  let entity = false;
  let block = false;
  for (const file of await readdir(converted)) {
    if (!file.endsWith(".zip")) continue;
    const entries = zipEntries(Buffer.from(await Bun.file(join(converted, file)).bytes()));
    const binding = (path: string, keys: string[]) => {
      const read = entries.get(path);
      if (!read) return undefined;
      const model = decodeJson(read().toString("utf8"));
      if (!isRecord(model)) return undefined;
      const textures = model["textures"];
      if (!isRecord(textures)) return undefined;
      const [key] = keys;
      if (!key) return undefined;
      const first = textures[key];
      return typeof first === "string" && keys.every((name) => textures[name] === first)
        ? first
        : undefined;
    };
    const matches = (id: string, expected: Uint8Array | undefined) => {
      const read = entries.get(`assets/viabedrock/textures/${id.slice("viabedrock:".length)}.png`);
      return !!read && samePixels(rgbaPixels(read()), expected);
    };
    const token = binding("assets/viabedrock/models/item_textures/stackanvil_probe_token/0.json", [
      "layer0",
    ]);
    item ||=
      token === "viabedrock:item/item_textures/items/probe_token" && matches(token, expectedItem);
    const faces = ["down", "east", "north", "south", "up", "west"];
    const probe = binding(
      "assets/viabedrock/models/entities/stackanvil/probe_entity/default_default.json",
      faces.map((face) => face.toUpperCase()),
    );
    entity ||= probe === "viabedrock:item/entities/entity/probe" && matches(probe, expectedEntity);
    block ||= [...entries.keys()].some((name) => {
      if (!/^assets\/viabedrock\/models\/block\/custom\/slot_\d+\.json$/u.test(name)) return false;
      const id = binding(name, faces);
      return !!id && id.startsWith("viabedrock:block/custom/") && matches(id, expectedBlock);
    });
  }
  return item && entity && block;
}

function sha256(bytes: Uint8Array): string {
  return createHash("sha256").update(bytes).digest("hex");
}

/** An interrupted download leaves a partial file, so replace any cached copy that fails its checksum. */
export async function cachedGeyserArtifact(
  file: string,
  pin: { url: string; sha256: string },
  download: typeof fetch = fetch,
): Promise<string> {
  if ((await Bun.file(file).exists()) && sha256(await Bun.file(file).bytes()) === pin.sha256)
    return file;
  const response = await download(pin.url, {
    headers: { "User-Agent": "StackAnvil/1.0 (https://github.com/StackAnvil/patches)" },
  });
  if (!response.ok) throw new Error(`Cannot download ${pin.url}: HTTP ${response.status}.`);
  const bytes = new Uint8Array(await response.arrayBuffer());
  if (sha256(bytes) !== pin.sha256) throw new Error("Geyser fixture artifact checksum mismatch.");
  await writeFile(file, bytes, { mode: 0o600 });
  return file;
}

async function artifact(name: keyof typeof pins.artifacts): Promise<string> {
  const pin = pins.artifacts[name];
  return cachedGeyserArtifact(join(cache, `${name}-${pin.sha256}.jar`), pin);
}

async function files(dir: string, suffix: string): Promise<string[]> {
  const entries = await readdir(dir, { withFileTypes: true });
  const paths = await Promise.all(
    entries.map((entry) =>
      entry.isDirectory()
        ? files(join(dir, entry.name), suffix)
        : Promise.resolve(entry.name.endsWith(suffix) ? [join(dir, entry.name)] : []),
    ),
  );
  return paths.flat();
}

export async function buildJavaProbe(): Promise<{
  paper: string;
  geyser: string;
  boar: string;
  plugin: string;
  extension: string;
}> {
  await mkdir(cache, { recursive: true, mode: 0o700 });
  const [paper, geyser, boar] = await Promise.all([
    artifact("paper"),
    artifact("geyser"),
    artifact("boar"),
  ]);
  const runtime = join(cache, `paper-${pins.artifacts.paper.sha256}`);
  await mkdir(runtime, { recursive: true });
  // Paperclip resolves and verifies the API and runtime dependencies of this pinned server.
  await execute("java", ["-Dpaperclip.patchonly=true", "-jar", paper], {
    cwd: runtime,
    maxBuffer: 16 * 1024 * 1024,
  });
  const classpath = [
    ...(await files(join(runtime, "libraries"), ".jar")),
    ...(await files(join(runtime, "versions"), ".jar")),
    geyser,
  ].join(delimiter);
  for (const module of ["plugin", "extension"] as const) {
    const classes = join(cache, `${module}-classes`);
    await rm(classes, { recursive: true, force: true });
    await mkdir(classes, { recursive: true });
    await execute(
      "javac",
      [
        "--release",
        "25",
        "-encoding",
        "utf8",
        "-classpath",
        classpath,
        "-d",
        classes,
        ...(await files(join(source, module, "src"), ".java")),
      ],
      { cwd: root, maxBuffer: 16 * 1024 * 1024 },
    );
    await execute(
      "jar",
      [
        "--create",
        "--file",
        join(cache, `${module}.jar`),
        "-C",
        classes,
        ".",
        "-C",
        join(source, module, "resources"),
        ".",
      ],
      { cwd: root },
    );
  }
  return {
    paper,
    geyser,
    boar,
    plugin: join(cache, "plugin.jar"),
    extension: join(cache, "extension.jar"),
  };
}

/** Geyser 2.12 logs this line once its loopback NetherNet signaling endpoint accepts joins. */
export const geyserStartedPattern = /Built-in signaling started on http:\/\/127\.0\.0\.1:\d+/u;

export function geyserConfig(port: number): string {
  if (!Number.isInteger(port) || port < 1 || port > 65_535)
    throw new Error("Invalid Geyser UDP port.");
  return `bedrock:
  address: 127.0.0.1
  port: ${port}
  transport: nethernet
  clone-remote-port: false
  signaling:
    mode: builtin
    stun-discovery: false
java:
  auth-type: offline
gameplay:
  enable-custom-content: true
  force-resource-packs: true
advanced:
  bedrock:
    broadcast-port: ${port}
    validate-bedrock-login: false
config-version: 12
`;
}

export async function installJavaProbe(home: string, port: number): Promise<string> {
  const artifacts = await buildJavaProbe();
  const plugins = join(home, "plugins");
  const geyserHome = join(plugins, "Geyser-Spigot");
  await mkdir(join(geyserHome, "extensions"), { recursive: true, mode: 0o700 });
  await mkdir(join(geyserHome, "packs"), { recursive: true });
  for (const [name, file] of Record.toEntries({
    "Geyser-Spigot": artifacts.geyser,
    StackAnvilProbe: artifacts.plugin,
  })) {
    await cp(file, join(plugins, `${name}.jar`));
  }
  await cp(artifacts.extension, join(geyserHome, "extensions", "StackAnvilProbe.jar"));
  await cp(artifacts.boar, join(geyserHome, "extensions", "Boar.jar"));
  await cp(join(source, "custom_mappings"), join(geyserHome, "custom_mappings"), {
    recursive: true,
  });
  await writeFile(join(geyserHome, "config.yml"), geyserConfig(port));
  const pack = join(cache, "resource_pack");
  await rm(pack, { recursive: true, force: true });
  await cp(join(source, "resource_pack"), pack, { recursive: true });
  // Give each run distinct pack content so a client cache cannot conceal fixture changes.
  await writeFile(join(pack, "stackanvil-run.txt"), home);
  await execute("jar", [
    "--create",
    "--no-manifest",
    "--file",
    join(geyserHome, "packs", "probe.mcpack"),
    "-C",
    pack,
    ".",
  ]);
  await writeFile(join(home, "geyser-pins.json"), `${JSON.stringify(pins, null, 2)}\n`);
  return artifacts.paper;
}

if (import.meta.main) {
  try {
    const destination = resolve(Bun.argv[2] ?? join(root, "dist", "test-packs", "java-probe"));
    await mkdir(destination, { recursive: true });
    await installJavaProbe(destination, 19_132);
    print(destination);
  } catch (error: unknown) {
    printError(error);
    process.exitCode = 1;
  }
}
