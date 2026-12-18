import { pixels } from "./graphics.ts";
import { cp, mkdir, readFile, readdir, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { Record, Schema } from "effect";
import { root } from "../model.ts";
import { parseJson } from "../guards.ts";
import { PackManifestSchema, registerWorldPack } from "./world-packs.ts";

const source = join(root, "test-packs", "resource-probe");
const packSource = join(source, "resource_pack");
const texturePath = "assets/viabedrock/textures/item/item_textures/items/resource_probe.png";
const blockstatePath = "assets/minecraft/blockstates/note_block.json";

const BlockstateSchema = Schema.Struct({
  variants: Schema.Record(Schema.String, Schema.Struct({ model: Schema.String })),
});
const ModelSchema = Schema.Struct({
  textures: Schema.optionalKey(Schema.Record(Schema.String, Schema.String)),
});

export async function installResourceProbe(
  serverHome: string,
  worldName: string,
  variant: "a" | "b",
  run: string,
): Promise<void> {
  const manifest = parseJson(
    PackManifestSchema,
    await readFile(join(packSource, "manifest.json"), "utf8"),
  );
  const patchVersion = manifest.header.version[2];
  if (!manifest.header.uuid || manifest.header.version.length !== 3 || patchVersion === undefined)
    throw new Error("Resource probe pack has an invalid manifest.");
  if (variant === "b") manifest.header.version[2] = patchVersion + 1;

  const pack = join(serverHome, "resource_packs", "stackanvil-resource-probe");
  for (const folder of ["entity", "models", "render_controllers", "particles"])
    await cp(join(packSource, folder), join(pack, folder), { recursive: true });
  await mkdir(join(pack, "textures", "entity"), { recursive: true });
  await cp(join(source, "variants", "probe-a.png"), join(pack, "textures", "entity", "pink.png"));
  await cp(join(source, "variants", "probe-b.png"), join(pack, "textures", "entity", "cyan.png"));
  await mkdir(join(pack, "textures", "items"), { recursive: true });
  await cp(join(packSource, "sounds"), join(pack, "sounds"), { recursive: true });
  await mkdir(join(pack, "textures", "blocks"), { recursive: true });
  await writeFile(join(pack, "manifest.json"), `${JSON.stringify(manifest, null, 2)}\n`);
  await cp(
    join(packSource, "textures", "item_texture.json"),
    join(pack, "textures", "item_texture.json"),
  );
  await cp(
    join(packSource, "textures", "terrain_texture.json"),
    join(pack, "textures", "terrain_texture.json"),
  );
  await cp(
    join(source, "variants", `probe-${variant}.png`),
    join(pack, "textures", "items", "resource_probe.png"),
  );
  await cp(
    join(source, "variants", `probe-${variant}.png`),
    join(pack, "textures", "blocks", "resource_probe.png"),
  );
  await writeFile(join(pack, "stackanvil-probe.txt"), `${run}\n`);

  const world = join(serverHome, "worlds", worldName);
  await mkdir(world, { recursive: true });
  await registerWorldPack(join(world, "world_resource_packs.json"), {
    pack_id: manifest.header.uuid,
    version: manifest.header.version,
  });

  const behaviorSource = join(source, "behavior_pack");
  const behaviorManifest = parseJson(
    PackManifestSchema,
    await readFile(join(behaviorSource, "manifest.json"), "utf8"),
  );
  const behavior = join(serverHome, "behavior_packs", "stackanvil-resource-probe");
  await cp(behaviorSource, behavior, { recursive: true });
  await registerWorldPack(join(world, "world_behavior_packs.json"), {
    pack_id: behaviorManifest.header.uuid,
    version: behaviorManifest.header.version,
  });
}

export function convertedPackCount(log: string): number {
  return log.match(/Converted resource packs in \d+ms/gu)?.length ?? 0;
}

export async function convertedTextureMatches(
  proxyHome: string,
  variant: "a" | "b",
  checkAudio = false,
): Promise<boolean> {
  const directory = join(proxyHome, "viabedrock", "server_packs", "converted");
  const expected = await readFile(join(source, "variants", `probe-${variant}.png`));
  let item = false;
  let block = false;
  for (const file of await readdir(directory)) {
    if (!file.endsWith(".zip")) continue;
    const zip = join(directory, file);
    const itemTexture = await zipEntry(zip, texturePath);
    if (itemTexture?.equals(expected) && (!checkAudio || (await hasProbeSound(zip)))) item = true;

    // StartGame can supply block models in a separate pack above the base icons.
    const blockstateData = await zipEntry(zip, blockstatePath);
    if (!blockstateData) continue;
    const blockstate = parseJson(BlockstateSchema, blockstateData.toString());
    const modelName = Record.values(blockstate.variants)
      .map((entry) => entry.model)
      .find((name) => name.startsWith("viabedrock:block/custom/slot_"));
    if (!modelName) continue;
    const modelPath = `assets/viabedrock/models/${modelName.slice("viabedrock:".length)}.json`;
    const modelData = await zipEntry(zip, modelPath);
    if (!modelData) continue;
    const model = parseJson(ModelSchema, modelData.toString());
    const textures = model.textures;
    if (!textures) continue;
    const texture = textures["all"] ?? textures["north"];
    if (!texture || !/^viabedrock:block\/custom\/[a-z0-9_/]+$/u.test(texture)) continue;
    if (
      !textures["all"] &&
      !["up", "down", "north", "south", "west", "east"].every((face) => textures[face] === texture)
    )
      continue;
    const blockTexture = await zipEntry(
      zip,
      `assets/viabedrock/textures/${texture.slice("viabedrock:".length)}.png`,
    );
    // The block converter re-encodes PNGs. Compare decoded pixels, including alpha.
    if (blockTexture && (await pixels(blockTexture)).equals(await pixels(expected))) block = true;
  }
  return item && block;
}

const SoundEvents = Schema.Record(
  Schema.String,
  Schema.Struct({ sounds: Schema.Array(Schema.Struct({ name: Schema.String })) }),
);

async function hasProbeSound(zip: string): Promise<boolean> {
  const data = await zipEntry(zip, "assets/viabedrock/sounds.json");
  if (!data) return false;
  const expected = await readFile(join(packSource, "sounds", "probe.ogg"));
  for (const event of Record.values(parseJson(SoundEvents, data.toString()))) {
    for (const { name } of event.sounds) {
      if (!/^viabedrock:sample\/[0-9a-f-]+$/u.test(name)) continue;
      const sample = await zipEntry(
        zip,
        `assets/viabedrock/sounds/${name.slice("viabedrock:".length)}.ogg`,
      );
      if (sample?.equals(expected)) return true;
    }
  }
  return false;
}

async function zipEntry(zip: string, path: string): Promise<Buffer | undefined> {
  const process = Bun.spawn(["unzip", "-p", zip, path], { stdout: "pipe", stderr: "pipe" });
  const data = Buffer.from(await new Response(process.stdout).arrayBuffer());
  return (await process.exited) === 0 ? data : undefined;
}
