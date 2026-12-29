import { createHash } from "node:crypto";
import { copyFile, mkdir, readFile, readdir, rename, rm, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { Schema } from "effect";
import { writeArchives } from "../libs/bedrock-assets/bun/index.ts";
import { builtinUiResource } from "./bedrock-ui.ts";
import { unxzArchive } from "../libs/bedrock-assets/bun/xz.ts";
import { nestedJarLimit, zipEntries } from "./zip.ts";

export const builtinAssetsResource = "assets/viafabricplus-bedrock/builtin";
/** The core image bundle that a shared add-on library reads from its nested ViaBedrock JAR. */
const coreImagesResource = "assets/viabedrock/builtin_images.zip.xz";
/** Bounds one decoded archive, a library archive or the core image bundle, as a stored ZIP. */
const archiveLimit = 64 * 1024 * 1024;

const sha256 = (bytes: Uint8Array) => createHash("sha256").update(bytes).digest("hex");

const isBuiltinAssetsManifest = Schema.is(
  Schema.Struct({
    format: Schema.Literal(1),
    version: Schema.String,
    protocolVersion: Schema.String,
    files: Schema.Finite,
    expandedBytes: Schema.Finite,
    archives: Schema.Array(
      Schema.Struct({
        name: Schema.String,
        sha256: Schema.String,
        files: Schema.Finite,
        expandedBytes: Schema.Finite,
      }),
    ),
    images: Schema.optional(
      Schema.Struct({ sha256: Schema.String, files: Schema.Finite, expandedBytes: Schema.Finite }),
    ),
  }),
);

/** Decodes one bundled xz archive into its ZIP entries. */
export async function archiveEntries(bytes: Buffer) {
  return zipEntries(await unxzArchive(bytes, archiveLimit));
}

const isCoreImageManifest = Schema.is(
  Schema.Struct({
    format: Schema.Literal(2),
    files: Schema.Array(
      Schema.Struct({
        path: Schema.String,
        sha256: Schema.String,
        ui: Schema.optional(Schema.Literal(true)),
      }),
    ),
  }),
);

/** The core image bundle and the core UI bundle that supplies its shared images. */
export interface CoreImages {
  images: Buffer;
  ui: Buffer;
}

/**
 * Decodes the core image bundle into its library files. A record marked `ui` has no entry in the
 * bundle: the core UI bundle carries the same bytes at the path inside the pack.
 */
export async function coreImageFiles({ images, ui }: CoreImages): Promise<Map<string, Buffer>> {
  const entries = await archiveEntries(images);
  const manifestBytes = entries.get("manifest.json")?.();
  const manifest: unknown = manifestBytes ? JSON.parse(manifestBytes.toString("utf8")) : undefined;
  if (!isCoreImageManifest(manifest)) throw new Error("Invalid core image bundle manifest");
  const uiEntries: ReadonlyMap<string, () => Buffer> = manifest.files.some((record) => record.ui)
    ? zipEntries(ui)
    : new Map();
  const files = new Map<string, Buffer>();
  let stored = 0;
  for (const record of manifest.files) {
    const resource = /^library\/[^/]+\/(textures\/.+)$/u.exec(record.path)?.[1];
    if (!record.ui) stored += 1;
    const bytes = record.ui
      ? resource === undefined
        ? undefined
        : uiEntries.get(resource)?.()
      : entries.get(record.path)?.();
    if (!bytes || files.has(record.path) || sha256(bytes) !== record.sha256)
      throw new Error(`Core image bundle identity mismatch: ${record.path}`);
    files.set(record.path, bytes);
  }
  if (entries.size !== stored + 1) throw new Error("The core image bundle has unindexed entries");
  return files;
}

export interface BuiltinAssets {
  /** The manifest and archives exactly as the add-on embeds them. */
  resources: Map<string, Buffer>;
  /** The decoded library files, without the core images. */
  files: Map<string, Buffer>;
}

/**
 * Verifies all versioned actor archives before they become Gradle inputs. A shared library keeps
 * its textures in the core image bundle, which must then complete the manifest totals.
 */
export async function verifyBuiltinAssets(
  directory: string,
  version: string,
  core?: CoreImages,
): Promise<BuiltinAssets> {
  const manifestBytes = await readFile(join(directory, "manifest.json"));
  const manifest: unknown = JSON.parse(manifestBytes.toString("utf8"));
  if (
    !isBuiltinAssetsManifest(manifest) ||
    manifest.version !== version ||
    manifest.protocolVersion !== version.split(".").slice(0, 3).join(".") ||
    manifest.archives.length === 0 ||
    manifest.archives.length > 16
  ) {
    throw new Error("Invalid bundled Bedrock actor manifest");
  }
  const resources = new Map<string, Buffer>([["manifest.json", manifestBytes]]);
  const names = new Set<string>();
  for (const archive of manifest.archives) {
    if (!/^builtin-\d{2}\.zip\.xz$/u.test(archive.name) || names.has(archive.name))
      throw new Error("Invalid bundled actor archive name");
    names.add(archive.name);
  }
  // Check each digest before decoding, and decode the archives concurrently.
  const decoded = await Promise.all(
    manifest.archives.map(async (archive) => {
      const bytes = await readFile(join(directory, archive.name));
      if (sha256(bytes) !== archive.sha256)
        throw new Error(`Bundled actor archive identity mismatch: ${archive.name}`);
      return { archive, bytes, entries: await archiveEntries(bytes) };
    }),
  );
  const files = new Map<string, Buffer>();
  let expanded = 0;
  for (const { archive, bytes, entries } of decoded) {
    let archiveExpanded = 0;
    for (const [path, read] of entries) {
      if (
        files.has(path) ||
        /[\\:\0]/u.test(path) ||
        path.split("/").some((part) => !part || part === "." || part === "..")
      ) {
        throw new Error("Invalid bundled actor resource path");
      }
      const contents = read();
      if (contents.length === 0) throw new Error(`Empty bundled actor resource: ${path}`);
      archiveExpanded += contents.length;
      if (expanded + archiveExpanded > 256 * 1024 * 1024 || files.size >= 32_768)
        throw new Error("Bundled actor resources exceed limits");
      files.set(path, contents);
    }
    if (entries.size !== archive.files || archiveExpanded !== archive.expandedBytes)
      throw new Error("Bundled actor archive contents mismatch");
    expanded += archiveExpanded;
    resources.set(archive.name, bytes);
  }
  if (manifest.images) {
    if (!core || sha256(core.images) !== manifest.images.sha256)
      throw new Error("The shared core image bundle does not match the actor manifest");
    let imageFiles = 0;
    let imageBytes = 0;
    for (const [path, bytes] of await coreImageFiles(core)) {
      if (files.has(path)) throw new Error(`Bundled actor archives repeat a core image: ${path}`);
      imageFiles += 1;
      imageBytes += bytes.length;
    }
    if (imageFiles !== manifest.images.files || imageBytes !== manifest.images.expandedBytes)
      throw new Error("The shared core image bundle contents mismatch");
    expanded += imageBytes;
    if (files.size + imageFiles !== manifest.files || expanded !== manifest.expandedBytes)
      throw new Error("Bundled actor manifest totals mismatch");
  } else if (files.size !== manifest.files || expanded !== manifest.expandedBytes)
    throw new Error("Bundled actor manifest totals mismatch");
  for (const path of [
    "entity/player.entity.json",
    "models/mobs.json",
    "animations/player.animation.json",
    "animation_controllers/player.animation_controllers.json",
    "render_controllers/player.render_controllers.json",
    "materials/entity.material",
  ]) {
    if (!files.has(`library/vanilla/${path}`))
      throw new Error(`Bundled actor resources are missing ${path}`);
  }
  if (
    ![...files.keys()].some((path) => /^library\/vanilla[^/]*\/attachables\/.+\.json$/u.test(path))
  )
    throw new Error("Bundled native equipment definitions are missing");
  return { resources, files };
}

/**
 * Checks every actor archive in the actual Fabric distributable. A shared library must find its
 * core images in the nested ViaBedrock JAR, and the add-on must not repeat core resources.
 */
export async function verifyEmbeddedBuiltinAssets(
  artifact: string,
  directory: string,
  version: string,
): Promise<void> {
  const embedded = zipEntries(await readFile(artifact));
  const cores = [...embedded].filter(([path]) =>
    /^META-INF\/jars\/ViaBedrock-[^/]+\.jar$/u.test(path),
  );
  const [core] = cores;
  const coreEntries = cores.length === 1 && core ? zipEntries(core[1](nestedJarLimit)) : undefined;
  const images = coreEntries?.get(coreImagesResource)?.();
  const ui = coreEntries?.get(builtinUiResource)?.();
  const { resources } = await verifyBuiltinAssets(
    directory,
    version,
    images && ui ? { images, ui } : undefined,
  );
  for (const [name, bytes] of resources) {
    if (!embedded.get(`${builtinAssetsResource}/${name}`)?.().equals(bytes))
      throw new Error(`The Bedrock add-on did not embed ${name}`);
  }
  const repeated = [...embedded.keys()].find((path) => path.startsWith("assets/viabedrock/"));
  if (repeated) throw new Error(`The Bedrock add-on repeats the core resource ${repeated}`);
}

/**
 * Prepares the add-on resource root for a full-stack build. The add-on's nested ViaBedrock JAR
 * already carries the core UI bundle and an image bundle derived from these archives, so this
 * root leaves out the core UI and repacks the archives without those images. The manifest keeps
 * the complete library totals and binds the archives to the exact image bundle.
 */
export async function prepareSharedAddOnAssets(
  source: string,
  version: string,
  coreImagesPath: string,
  output: string,
): Promise<string> {
  const sourceLibrary = join(source, builtinAssetsResource);
  const sourceManifest = await readFile(join(sourceLibrary, "manifest.json"));
  const coreImages = await readFile(coreImagesPath);
  const core = { images: coreImages, ui: await readFile(join(source, builtinUiResource)) };
  // The prepared root also carries the add-on's other resources, such as the OreUI bundle, so a
  // change to any of them must replace the prepared copy.
  const addOnResources = join(source, "assets", "viafabricplus-bedrock");
  const addOnFiles = (await readdir(addOnResources, { withFileTypes: true }))
    .filter((entry) => entry.name !== "builtin")
    .toSorted((a, b) => a.name.localeCompare(b.name, "en"));
  const resourceDigests: string[] = [];
  for (const entry of addOnFiles) {
    if (!entry.isFile()) throw new Error(`Unexpected add-on resource directory: ${entry.name}`);
    resourceDigests.push(
      `${entry.name}:${sha256(await readFile(join(addOnResources, entry.name)))}`,
    );
  }
  const identity = {
    source: sha256(sourceManifest),
    images: sha256(coreImages),
    resources: sha256(Buffer.from(resourceDigests.join("\n"))),
  };
  const library = join(output, builtinAssetsResource);
  const previous = await readFile(join(library, "manifest.json"), "utf8").catch(() => undefined);
  if (previous) {
    const prepared: unknown = JSON.parse(previous);
    if (
      isPreparedManifest(prepared) &&
      prepared.source === identity.source &&
      prepared.images.sha256 === identity.images &&
      prepared.resources === identity.resources &&
      (await verifyBuiltinAssets(library, version, core)
        .then(() => true)
        .catch(() => false))
    )
      return output;
  }
  const { files } = await verifyBuiltinAssets(sourceLibrary, version);
  let imageFiles = 0;
  let imageBytes = 0;
  for (const [path, bytes] of await coreImageFiles(core)) {
    if (!files.get(path)?.equals(bytes))
      throw new Error(`The core image bundle does not match the add-on resource ${path}`);
    files.delete(path);
    imageFiles += 1;
    imageBytes += bytes.length;
  }
  if (imageFiles === 0) throw new Error("The core image bundle has no images");
  const manifest: unknown = JSON.parse(sourceManifest.toString("utf8"));
  if (!isBuiltinAssetsManifest(manifest)) throw new Error("Invalid bundled Bedrock actor manifest");
  const staging = `${output}.staging`;
  await rm(staging, { recursive: true, force: true });
  const stagedLibrary = join(staging, builtinAssetsResource);
  await mkdir(stagedLibrary, { recursive: true });
  const archives = await writeArchives(files, stagedLibrary);
  const { format, version: assetVersion, protocolVersion } = manifest;
  await writeFile(
    join(stagedLibrary, "manifest.json"),
    `${JSON.stringify(
      {
        format,
        version: assetVersion,
        protocolVersion,
        files: manifest.files,
        expandedBytes: manifest.expandedBytes,
        archives,
        images: { sha256: identity.images, files: imageFiles, expandedBytes: imageBytes },
        source: identity.source,
        resources: identity.resources,
      },
      null,
      2,
    )}\n`,
  );
  await copyFile(join(sourceLibrary, "NOTICE.txt"), join(stagedLibrary, "NOTICE.txt"));
  // Keep the add-on's other resources, such as the OreUI bundle, beside the repacked library.
  for (const entry of addOnFiles) {
    await copyFile(
      join(addOnResources, entry.name),
      join(staging, "assets", "viafabricplus-bedrock", entry.name),
    );
  }
  await verifyBuiltinAssets(stagedLibrary, version, core);
  await rm(output, { recursive: true, force: true });
  await rename(staging, output);
  return output;
}

const isPreparedManifest = Schema.is(
  Schema.Struct({
    source: Schema.String,
    images: Schema.Struct({ sha256: Schema.String }),
    resources: Schema.String,
  }),
);
