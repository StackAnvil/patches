import { afterEach, expect, test } from "bun:test";
import { createHash } from "node:crypto";
import { mkdir, mkdtemp, readFile, rm, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { tmpdir } from "node:os";
import { assetZip, writeArchives } from "../scripts/bundle-bedrock-assets.ts";
import {
  builtinImageBundle,
  builtinImagesResource,
  prepareBuiltinImages,
  preparedUiImagesResource,
  verifyPreparedUiImages,
  verifyEmbeddedBuiltinImages,
} from "../src/bedrock-images.ts";
import { archiveEntries, coreImageFiles } from "../src/bedrock-assets.ts";
import { zipEntries } from "../src/zip.ts";

function preparedImages(source: Buffer, tga?: Buffer, png?: Buffer) {
  const index = Buffer.alloc(44 + (tga ? 68 : 0));
  index.writeUInt32BE(0x5549504e, 0);
  index.writeUInt32BE(1, 4);
  createHash("sha256").update(source).digest().copy(index, 8);
  index.writeInt32BE(tga ? 1 : 0, 40);
  const files = new Map<string, Uint8Array>([["0-index", index]]);
  if (tga && png) {
    const key = createHash("sha256").update(tga).digest();
    key.copy(index, 44);
    createHash("sha256").update(png).digest().copy(index, 76);
    index.writeInt32BE(png.length, 108);
    files.set(`${key.toString("hex")}.png`, png);
  }
  return assetZip(files);
}

const temporary: string[] = [];
afterEach(async () => {
  for (const path of temporary.splice(0)) await rm(path, { recursive: true, force: true });
});

test("retains native bytes, path casing and numeric image overlay order without actor resources", async () => {
  const files = new Map<string, Uint8Array>([
    ["library/vanilla_1.16.100/textures/items/Test.tga", new Uint8Array([30, 40])],
    ["library/vanilla_base/textures/items/Test.png", new Uint8Array([10, 20])],
    ["library/vanilla/textures/flipbook_textures.json", Buffer.from("[]")],
    ["library/vanilla/textures/blocks/tile.jpeg", new Uint8Array([0xff, 0xd8, 0xff])],
    ["library/vanilla/textures/item_texture.json", Buffer.from('{"texture_data":{}}')],
    ["library/vanilla_1.16/textures/items/Test.png", new Uint8Array([20, 30])],
    ["library/vanilla/entity/player.entity.json", Buffer.from("{}")],
  ]);
  const entries = await archiveEntries(await builtinImageBundle(files, "1.26.51.1"));
  const manifest = JSON.parse(entries.get("manifest.json")!().toString("utf8"));
  expect(manifest.packs).toEqual(["vanilla", "vanilla_base", "vanilla_1.16", "vanilla_1.16.100"]);
  expect(entries.size).toBe(7);
  for (const file of manifest.files) {
    const original = Buffer.from(files.get(file.path)!);
    expect(entries.get(file.path)!()).toEqual(original);
    expect(file.sha256).toBe(createHash("sha256").update(original).digest("hex"));
  }
  expect(await builtinImageBundle(files, "1.26.51.1")).toEqual(
    await builtinImageBundle(new Map([...files].reverse()), "1.26.51.1"),
  );
});

test("stores an image once when the core UI bundle carries the same bytes at its pack path", async () => {
  const shared = "library/vanilla/textures/ui/button.png",
    changed = "library/vanilla_1.16/textures/ui/button.png",
    converted = "library/vanilla/textures/ui/panel.tga";
  const ui = new Map([
    ["textures/ui/button.png", Buffer.from("button")],
    ["textures/ui/panel.tga", Buffer.from("panel")],
  ]);
  const files = new Map([
    [shared, Buffer.from("button")],
    [changed, Buffer.from("button v2")],
    [converted, Buffer.from("panel")],
  ]);
  const bundle = await builtinImageBundle(files, "1.26.51.1", ui);
  const entries = await archiveEntries(bundle);
  expect(entries.has(shared)).toBe(false);
  expect(entries.has(changed)).toBe(true);
  // The build converts TGA files from this bundle alone, so they stay in it.
  expect(entries.has(converted)).toBe(true);
  expect(await coreImageFiles({ images: bundle, ui: assetZip(ui) })).toEqual(files);
  await expect(
    coreImageFiles({
      images: bundle,
      ui: assetZip(new Map([["textures/ui/button.png", Buffer.from("other")]])),
    }),
  ).rejects.toThrow(shared);
});

test("rejects empty, unsafe and ambiguous native image layers", async () => {
  for (const files of [
    new Map(),
    new Map([["library/vanilla/textures/../secret.png", Buffer.from([1])]]),
    new Map([
      ["library/vanilla_1.16/textures/test.png", Buffer.from([1])],
      ["library/vanilla_1.16.0/textures/test.png", Buffer.from([2])],
    ]),
  ]) {
    await expect(builtinImageBundle(files, "1.26.51.1")).rejects.toThrow();
  }
});

test("verifies exact packaged image bytes in core, proxy and nested client distributions", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-images-"));
  temporary.push(directory);
  const bundle = join(directory, "images.zip.xz"),
    artifact = join(directory, "artifact.jar");
  const images = await builtinImageBundle(
    new Map([["library/vanilla/textures/items/test.png", Buffer.from([1, 2, 3])]]),
    "1.26.51.1",
  );
  await writeFile(bundle, images);
  for (const project of ["viabedrock", "viaproxy", "viafabricplus-bedrock"]) {
    const core = assetZip(
      new Map([
        [builtinImagesResource, images],
        [preparedUiImagesResource, preparedImages(images)],
      ]),
    );
    await writeFile(
      artifact,
      project === "viafabricplus-bedrock"
        ? assetZip(new Map([["META-INF/jars/ViaBedrock-test.jar", core]]))
        : core,
    );
    await verifyEmbeddedBuiltinImages(artifact, project, bundle);
    const missingCatalog = assetZip(new Map([[builtinImagesResource, images]]));
    await writeFile(
      artifact,
      project === "viafabricplus-bedrock"
        ? assetZip(new Map([["META-INF/jars/ViaBedrock-test.jar", missingCatalog]]))
        : missingCatalog,
    );
    await expect(verifyEmbeddedBuiltinImages(artifact, project, bundle)).rejects.toThrow(
      "prepared",
    );
    await writeFile(
      artifact,
      project === "viafabricplus-bedrock"
        ? assetZip(new Map([["META-INF/jars/ViaBedrock-test.jar", core]]))
        : core,
    );
    await writeFile(bundle, Buffer.from("changed"));
    await expect(verifyEmbeddedBuiltinImages(artifact, project, bundle)).rejects.toThrow();
    await writeFile(bundle, images);
  }
});

test("rejects prepared images whose source, payload or dimensions differ from the native bundle", async () => {
  const tga = Buffer.alloc(22);
  tga[2] = 2;
  tga[12] = 1;
  tga[14] = 1;
  tga[16] = 32;
  tga[17] = 0x20;
  const source = await builtinImageBundle(
    new Map([["library/vanilla/textures/test.tga", tga]]),
    "1.26.51.1",
  );
  const png = Buffer.from(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVQIHWP4z8DwHwAFgAI/ScLttAAAAABJRU5ErkJggg==",
    "base64",
  );
  await verifyPreparedUiImages(preparedImages(source, tga, png), source);
  await expect(
    verifyPreparedUiImages(preparedImages(source, tga, png), Buffer.from("other")),
  ).rejects.toThrow();
  const changed = Buffer.from(png);
  changed.writeUInt32BE(2, 16);
  await expect(verifyPreparedUiImages(preparedImages(source, tga, changed), source)).rejects.toThrow();
  const catalog = zipEntries(preparedImages(source, tga, png));
  const files = new Map([...catalog].map(([name, read]) => [name, read()]));
  const image = [...files.keys()].find((name) => name.endsWith(".png"))!;
  const damaged = Buffer.from(png);
  damaged[damaged.length - 1] = damaged[damaged.length - 1]! ^ 1;
  files.set(image, damaged);
  await expect(verifyPreparedUiImages(assetZip(files), source)).rejects.toThrow();
  files.delete(image);
  await expect(verifyPreparedUiImages(assetZip(files), source)).rejects.toThrow();
});

test("reuses a prepared image bundle only while its source manifest and UI bundle are unchanged", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-image-cache-"));
  temporary.push(directory);
  const source = join(directory, "builtin");
  const output = join(directory, "images", "builtin_images.zip.xz");
  const write = async (texture: Buffer) => {
    const files = new Map<string, Uint8Array>(
      [
        "entity/player.entity.json",
        "models/mobs.json",
        "animations/player.animation.json",
        "animation_controllers/player.animation_controllers.json",
        "render_controllers/player.render_controllers.json",
        "materials/entity.material",
        "attachables/shield.json",
      ].map((path) => [`library/vanilla/${path}`, Buffer.from("{}")]),
    );
    files.set("library/vanilla/textures/pig.png", texture);
    await rm(source, { recursive: true, force: true });
    await mkdir(source, { recursive: true });
    const archives = await writeArchives(files, source);
    const expandedBytes = [...files.values()].reduce((sum, bytes) => sum + bytes.length, 0);
    await writeFile(
      join(source, "manifest.json"),
      JSON.stringify({ format: 1, version: "1.26.51.1", protocolVersion: "1.26.51", files: files.size, expandedBytes, archives }),
    );
  };
  const texture = async () =>
    (await archiveEntries(await readFile(output))).get("library/vanilla/textures/pig.png")?.();
  const ui = join(directory, "builtin_ui.zip");
  await writeFile(ui, assetZip(new Map([["ui/ui_common.json", Buffer.from("{}")]])));
  await write(Buffer.from("pig"));
  await prepareBuiltinImages(source, "1.26.51.1", output, ui);
  await writeFile(output, Buffer.from("edited"));
  await prepareBuiltinImages(source, "1.26.51.1", output, ui);
  expect((await readFile(output)).toString()).toBe("edited");
  await write(Buffer.from("cow"));
  await prepareBuiltinImages(source, "1.26.51.1", output, ui);
  expect((await texture())?.toString()).toBe("cow");
  // A UI bundle that now carries the texture takes it out of the image bundle.
  await writeFile(ui, assetZip(new Map([["textures/pig.png", Buffer.from("cow")]])));
  await prepareBuiltinImages(source, "1.26.51.1", output, ui);
  expect(await texture()).toBeUndefined();
});
