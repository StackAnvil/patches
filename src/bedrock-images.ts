import { createHash } from "node:crypto";
import { existsSync } from "node:fs";
import { mkdir, readFile, rm, writeFile } from "node:fs/promises";
import { dirname, join } from "node:path";
import { assetZip } from "../libs/bedrock-assets/bun/index.ts";
import { archiveEntries, verifyBuiltinAssets } from "./bedrock-assets.ts";
import { xzArchive } from "../libs/bedrock-assets/bun/xz.ts";
import { nestedJarLimit, zipEntries } from "./zip.ts";
import { Number as Num } from "effect";

export const builtinImagesResource = "assets/viabedrock/builtin_images.zip.xz";
export const preparedUiImagesResource = "assets/viabedrock/builtin_ui_images.zip";

const tuple = (name: string) =>
  name === "vanilla"
    ? [-2, 0, 0]
    : name === "vanilla_base"
      ? [-1, 0, 0]
      : Array.from({ length: 3 }, (_, index) => Number(name.slice(8).split(".")[index] ?? 0));

/**
 * Keep the native image layers and atlases in their original overlay order. The bundle uses the
 * same stored ZIP inside xz as the actor archives.
 *
 * The core JAR also carries the UI bundle, whose UI textures are mostly the same files. An image
 * with the same bytes at the same path inside the UI bundle is listed with `ui: true` and has no
 * entry here, so the core JAR stores it once. PNG data does not compress further, so each copy
 * cost its full size. TGA files stay in the bundle, because the build converts them to PNG from
 * this bundle alone.
 */
export async function builtinImageBundle(
  files: ReadonlyMap<string, Uint8Array>,
  version: string,
  ui: ReadonlyMap<string, Uint8Array> = new Map(),
) {
  if (!/^\d+\.\d+\.\d+\.\d+$/u.test(version)) throw new Error("Invalid built-in image version");
  const images = new Map<string, Uint8Array>();
  const packs = new Set<string>();
  for (const [path, bytes] of files) {
    const [, pack, texture] =
      /^library\/(vanilla(?:_base|_\d+\.\d+(?:\.\d+)?)?)\/(textures\/.+)$/u.exec(path) ?? [];
    if (pack === undefined || texture === undefined) continue;
    if (
      !/\.(png|jpe?g|tga)$/u.test(texture) &&
      ![
        "textures/item_texture.json",
        "textures/terrain_texture.json",
        "textures/flipbook_textures.json",
      ].includes(texture)
    )
      continue;
    if (
      path.split("/").some((part) => !part || part === "." || part === "..") ||
      /[\\:\0]/u.test(path)
    )
      throw new Error("Invalid native image path");
    if (bytes.length === 0 || bytes.length > 32 * 1024 * 1024)
      throw new Error("Invalid native image size");
    packs.add(pack);
    images.set(path, bytes);
  }
  const ordered = [...packs].toSorted((a, b) => {
    const left = tuple(a),
      right = tuple(b);
    for (let index = 0; index < 3; index++) {
      const difference = (left[index] ?? 0) - (right[index] ?? 0);
      if (difference) return difference;
    }
    return 0;
  });
  for (const [index, current] of ordered.entries()) {
    const previous = ordered[index - 1];
    if (
      previous !== undefined &&
      tuple(previous).every((value, part) => value === (tuple(current)[part] ?? 0))
    )
      throw new Error("Ambiguous native image overlay");
  }
  if (
    images.size === 0 ||
    images.size > 32_768 ||
    [...images.values()].reduce((sum, bytes) => sum + bytes.length, 0) > 256 * 1024 * 1024
  )
    throw new Error("Invalid native image bundle size");
  const shared = new Set<string>();
  for (const [path, bytes] of images) {
    const resource = path.slice(path.indexOf("/", "library/".length) + 1);
    const copy = ui.get(resource);
    if (!resource.endsWith(".tga") && copy && Buffer.from(copy).equals(bytes)) shared.add(path);
  }
  const manifest = {
    format: 2,
    version,
    packs: ordered,
    files: [...images]
      .toSorted(([a], [b]) => a.localeCompare(b, "en"))
      .map(([path, bytes]) => {
        const sha256 = createHash("sha256").update(bytes).digest("hex");
        return shared.has(path) ? { path, sha256, ui: true } : { path, sha256 };
      }),
  };
  const stored = new Map<string, Uint8Array>([
    ...[...images].filter(([path]) => !shared.has(path)),
    ["manifest.json", Buffer.from(JSON.stringify(manifest))],
  ]);
  return xzArchive(assetZip(stored, { store: true }));
}

/** Change this when `builtinImageBundle` writes different bytes for the same source. */
const imageBundleFormat = "stored-zip-xz-3";

/**
 * Derive image-only resources from the same verified licensed source used by the add-on. Encoding
 * takes several seconds, so a sidecar records the source manifest and UI bundle digests, and a
 * later build with the same sources reuses the bundle.
 */
export async function prepareBuiltinImages(
  directory: string,
  version: string,
  output: string,
  uiBundle: string,
) {
  const ui = await readFile(uiBundle);
  const identity = createHash("sha256")
    .update(imageBundleFormat)
    .update(await readFile(join(directory, "manifest.json")))
    .update(ui)
    .digest("hex");
  const sidecar = `${output}.source`;
  const previous = await readFile(sidecar, "utf8").catch(() => undefined);
  if (previous === identity && existsSync(output)) return output;
  const { files } = await verifyBuiltinAssets(directory, version);
  const uiFiles = new Map([...zipEntries(ui)].map(([path, read]) => [path, read()]));
  const bytes = await builtinImageBundle(files, version, uiFiles);
  await mkdir(dirname(output), { recursive: true });
  await rm(sidecar, { force: true });
  await writeFile(output, bytes);
  await writeFile(sidecar, identity);
  return output;
}

/** Verify the exact core resource in both shaded and nested consumers. */
export async function verifyEmbeddedBuiltinImages(
  artifact: string,
  project: string,
  bundle: string,
) {
  let entries = zipEntries(await readFile(artifact));
  if (project === "viafabricplus-bedrock") {
    const [core, ...otherCores] = [...entries].filter(([path]) =>
      /^META-INF\/jars\/ViaBedrock-[^/]+\.jar$/u.test(path),
    );
    if (!core || otherCores.length > 0)
      throw new Error("The Bedrock add-on must embed exactly one core JAR");
    entries = zipEntries(core[1](nestedJarLimit));
  }
  const nativeImages = await readFile(bundle);
  if (!entries.get(builtinImagesResource)?.().equals(nativeImages))
    throw new Error(`${project} did not embed the verified native image bundle`);
  const catalog = entries.get(preparedUiImagesResource)?.();
  if (!catalog) throw new Error(`${project} did not embed prepared native UI images`);
  await verifyPreparedUiImages(catalog, nativeImages);
}

const sha256Digest = (bytes: Uint8Array) => createHash("sha256").update(bytes).digest();

/**
 * Bind generated PNGs to the verified native bundle and reject incomplete or damaged packaging.
 * The catalog index names the digest of the xz bundle file.
 */
export async function verifyPreparedUiImages(catalog: Buffer, source: Buffer) {
  const entries = zipEntries(catalog);
  const index = entries.get("0-index")?.();
  if (
    !index ||
    index.length < 44 ||
    catalog.readUInt32LE(0) !== 0x04_03_4b_50 ||
    catalog.readUInt16LE(26) !== 7 ||
    catalog.subarray(30, 37).toString("utf8") !== "0-index" ||
    index.readUInt32BE(0) !== 0x55_49_50_4e ||
    index.readUInt32BE(4) !== 1 ||
    !index.subarray(8, 40).equals(sha256Digest(source))
  )
    throw new Error("Prepared UI image source or format does not match");
  const count = index.readInt32BE(40);
  if (
    !Num.between(count, { minimum: 0, maximum: 32_768 }) ||
    index.length !== 44 + count * 68 ||
    entries.size !== count + 1
  )
    throw new Error("Invalid prepared UI image index");
  const sources = new Map<string, Buffer>();
  for (const [path, read] of await archiveEntries(source))
    if (path.endsWith(".tga")) {
      const bytes = read();
      sources.set(sha256Digest(bytes).toString("hex"), bytes);
    }
  const seen = new Set<string>();
  let total = 0;
  for (let i = 0; i < count; i++) {
    const offset = 44 + i * 68;
    const key = index.subarray(offset, offset + 32).toString("hex");
    const original = sources.get(key),
      png = entries.get(`${key}.png`)?.();
    const length = index.readInt32BE(offset + 64);
    total += length;
    if (
      seen.has(key) ||
      !original ||
      original.length < 18 ||
      original.length > 16 * 1024 * 1024 ||
      !png ||
      length < 33 ||
      length > 16 * 1024 * 1024 ||
      total > 64 * 1024 * 1024 ||
      png.length !== length ||
      !sha256Digest(png).equals(index.subarray(offset + 32, offset + 64)) ||
      !png.subarray(0, 8).equals(Buffer.from([137, 80, 78, 71, 13, 10, 26, 10])) ||
      png.readUInt32BE(8) !== 13 ||
      png.readUInt32BE(12) !== 0x49_48_44_52 ||
      png.readUInt32BE(16) === 0 ||
      png.readUInt32BE(20) === 0 ||
      png.readUInt32BE(16) > 16_384 ||
      png.readUInt32BE(20) > 16_384 ||
      png.readUInt32BE(16) * png.readUInt32BE(20) > 16 * 1024 * 1024 ||
      png.readUInt32BE(16) !== original.readUInt16LE(12) ||
      png.readUInt32BE(20) !== original.readUInt16LE(14)
    )
      throw new Error("Prepared UI image does not match its source or checksum");
    seen.add(key);
  }
}
