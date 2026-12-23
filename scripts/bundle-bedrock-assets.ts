import { createHash } from "node:crypto";
import { lstat, mkdir, readFile, readdir, rename, rm, writeFile } from "node:fs/promises";
import { dirname, join, relative } from "node:path";
import { deflateRawSync } from "node:zlib";
import { Schema } from "effect";
import JSON5 from "json5";
import { isRecord, parseJson, stringProperty } from "../src/guards.ts";
import { print } from "../src/output.ts";
import { decodeSoundBank, encodeOpusSound } from "../src/sound-bank.ts";
import { xzArchive } from "../src/xz.ts";

export const ResourcePackManifestSchema = Schema.Struct({
  header: Schema.Struct({ version: Schema.Array(Schema.Finite) }),
});

/**
 * LZMA2 decodes several times slower than inflate, so the add-on decodes archives in parallel. At
 * 24 MiB each, the library splits into about ten archives that a 32 MiB dictionary covers whole.
 */
const archiveLimit = 24 * 1024 * 1024;
const fileLimit = 32 * 1024 * 1024;
const totalLimit = 256 * 1024 * 1024;
const libraryDirectories = new Set([
  "models",
  "animations",
  "animation_controllers",
  "render_controllers",
  "entity",
  "attachables",
  "materials",
  "sounds",
  "particles",
  "texts",
  "textures",
]);

function validPath(name: string) {
  return (
    !/[\\:\0]/u.test(name) &&
    name.split("/").every((part) => part !== "" && part !== "." && part !== "..")
  );
}

export function readBedrockArchive(data: Uint8Array): Map<string, Buffer> {
  const bytes = Buffer.from(data.buffer, data.byteOffset, data.byteLength);
  if (
    bytes.length < 16 ||
    bytes.readBigUInt64LE(0) !== 0x26_70_52_a0_b1_25_27_7dn ||
    bytes.readUInt32LE(12) !== 1
  ) {
    throw new Error("Invalid Bedrock archive header");
  }
  const count = bytes.readUInt32LE(8);
  const content = 16 + count * 256;
  if (count > 4096 || content > bytes.length) throw new Error("Invalid Bedrock archive index");
  const result = new Map<string, Buffer>();
  let expanded = 0;
  for (let index = 0; index < count; index++) {
    const record = 16 + index * 256;
    const length = bytes.readUInt8(record);
    if (length === 0 || length > 247) throw new Error("Invalid Bedrock archive name");
    const name = new TextDecoder("utf-8", { fatal: true }).decode(
      bytes.subarray(record + 1, record + 1 + length),
    );
    const offset = bytes.readUInt32LE(record + 248);
    const size = bytes.readUInt32LE(record + 252);
    expanded += size;
    if (
      !validPath(name) ||
      result.has(name) ||
      size > fileLimit ||
      expanded > totalLimit ||
      content + offset + size > bytes.length
    ) {
      throw new Error("Invalid Bedrock archive entry");
    }
    result.set(name, bytes.subarray(content + offset, content + offset + size));
  }
  return result;
}

const crcTable = Array.from({ length: 256 }, (_, value) => {
  let crc = value;
  for (let bit = 0; bit < 8; bit++) crc = crc & 1 ? 0xed_b8_83_20 ^ (crc >>> 1) : crc >>> 1;
  return crc >>> 0;
});

function crc32(bytes: Uint8Array) {
  let crc = 0xff_ff_ff_ff;
  for (const byte of bytes) crc = (crcTable[(crc ^ byte) & 0xff] ?? 0) ^ (crc >>> 8);
  return (crc ^ 0xff_ff_ff_ff) >>> 0;
}

/**
 * Stable ZIP entries retain native paths and bytes, with no host timestamps. Stored entries suit an
 * archive that is later compressed as a whole, so that matches can span files.
 */
export function assetZip(
  files: ReadonlyMap<string, Uint8Array>,
  { store = false }: { store?: boolean } = {},
): Buffer {
  const local: Uint8Array[] = [];
  const central: Buffer[] = [];
  let offset = 0;
  for (const [path, bytes] of [...files].toSorted(([a], [b]) => a.localeCompare(b, "en"))) {
    if (!validPath(path)) throw new Error("Invalid bundled asset path");
    const name = Buffer.from(path);
    const compressed = store ? bytes : deflateRawSync(bytes, { level: 9 });
    const crc = crc32(bytes);
    const header = Buffer.alloc(30);
    header.writeUInt32LE(0x04_03_4b_50);
    header.writeUInt16LE(store ? 10 : 20, 4);
    header.writeUInt16LE(0x8_00, 6);
    header.writeUInt16LE(store ? 0 : 8, 8);
    header.writeUInt16LE(33, 12); // 1980-01-01.
    header.writeUInt32LE(crc, 14);
    header.writeUInt32LE(compressed.length, 18);
    header.writeUInt32LE(bytes.length, 22);
    header.writeUInt16LE(name.length, 26);
    const directory = Buffer.alloc(46);
    directory.writeUInt32LE(0x02_01_4b_50);
    directory.writeUInt16LE(store ? 10 : 20, 4);
    header.copy(directory, 6, 4, 30);
    directory.writeUInt32LE(offset, 42);
    local.push(header, name, compressed);
    central.push(directory, name);
    offset += header.length + name.length + compressed.length;
  }
  const directory = Buffer.concat(central);
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06_05_4b_50);
  end.writeUInt16LE(files.size, 8);
  end.writeUInt16LE(files.size, 10);
  end.writeUInt32LE(directory.length, 12);
  end.writeUInt32LE(offset, 16);
  return Buffer.concat([...local, directory, end]);
}

export interface ArchiveRecord {
  name: string;
  sha256: string;
  files: number;
  expandedBytes: number;
}

/**
 * Split resources into numbered stable archives in path order, each below the archive limit. Each
 * archive is a ZIP with stored entries inside one xz stream. Its manifest digest covers the xz
 * bytes that the add-on embeds, so readers check it before they spend time decoding.
 */
export async function writeArchives(
  files: ReadonlyMap<string, Uint8Array>,
  directory: string,
): Promise<ArchiveRecord[]> {
  const batches: { files: Map<string, Uint8Array>; bytes: number }[] = [];
  let batch = { files: new Map<string, Uint8Array>(), bytes: 0 };
  for (const [path, bytes] of [...files].toSorted(([a], [b]) => a.localeCompare(b, "en"))) {
    if (batch.bytes + bytes.length > archiveLimit && batch.files.size > 0) {
      batches.push(batch);
      batch = { files: new Map(), bytes: 0 };
    }
    batch.files.set(path, bytes);
    batch.bytes += bytes.length;
  }
  if (batch.files.size > 0) batches.push(batch);
  const write = async (
    { files: entries, bytes: expandedBytes }: (typeof batches)[number],
    index: number,
  ): Promise<ArchiveRecord> => {
    const name = `builtin-${String(index + 1).padStart(2, "0")}.zip.xz`;
    const bytes = await xzArchive(assetZip(entries, { store: true }));
    await writeFile(join(directory, name), bytes);
    return {
      name,
      sha256: createHash("sha256").update(bytes).digest("hex"),
      files: entries.size,
      expandedBytes,
    };
  };
  // Each xz encoder holds several hundred MB, so two at a time bounds memory and still halves the time.
  const archives: ArchiveRecord[] = [];
  for (let index = 0; index < batches.length; index += 2)
    archives.push(
      ...(await Promise.all(
        batches.slice(index, index + 2).map((entry, offset) => write(entry, index + offset)),
      )),
    );
  return archives;
}

async function* walk(root: string): AsyncGenerator<string> {
  for (const entry of (await readdir(root, { withFileTypes: true })).toSorted((a, b) =>
    a.name.localeCompare(b.name, "en"),
  )) {
    const path = join(root, entry.name);
    if (entry.isSymbolicLink()) throw new Error("Bedrock assets contain a symbolic link");
    if (entry.isDirectory()) yield* walk(path);
    else if (entry.isFile()) yield path;
  }
}

function attachableIdentifier(bytes: Buffer): string | undefined {
  const document: unknown = JSON5.parse(bytes.toString("utf8"));
  const attachable = isRecord(document) ? document["minecraft:attachable"] : undefined;
  return stringProperty(isRecord(attachable) ? attachable["description"] : undefined, "identifier");
}

export async function bundleBedrockAssets(game: string, version: string, destination: string) {
  if (!/^\d+\.\d+\.\d+\.\d+$/u.test(version))
    throw new Error("Expected a four-part Bedrock version");
  const protocolVersion = version.split(".").slice(0, 3).join(".");
  const source = join(game, "data", "resource_packs");
  const latest = parseJson(
    ResourcePackManifestSchema,
    await readFile(join(source, `vanilla_${protocolVersion}`, "manifest.json"), "utf8"),
  );
  if (latest.header.version.join(".") !== protocolVersion)
    throw new Error("Bedrock resource version mismatch");
  const files = new Map<string, Buffer>();
  let expandedBytes = 0;
  for (const pack of (await readdir(source)).toSorted()) {
    if (pack !== "persona" && !/^vanilla(?:_base|_\d+\.\d+(?:\.\d+)?)?$/u.test(pack)) continue;
    const packRoot = join(source, pack);
    for await (const original of walk(packRoot)) {
      const path = relative(packRoot, original).replaceAll("\\", "/");
      const archived = path.startsWith("__brarchive/") && path.endsWith(".brarchive");
      const logical = archived ? path.slice("__brarchive/".length, -".brarchive".length) : path;
      if (path.endsWith(".bol-orig")) continue;
      if (
        pack !== "persona" &&
        !(
          path === "manifest.json" ||
          path === "sounds.json" ||
          (libraryDirectories.has(logical.split("/")[0] ?? "") &&
            (archived || /\.(json|material|lang|fsb|ogg|wav|png|jpe?g|tga)$/u.test(path)))
        )
      )
        continue;
      const saved = `${original}.bol-orig`;
      const stat = await lstat(saved).catch(() => null);
      if (stat?.isSymbolicLink()) throw new Error("Original Bedrock asset is a symbolic link");
      const bytes = await readFile(stat?.isFile() ? saved : original);
      if (bytes.length > fileLimit) throw new Error(`Bedrock asset exceeds file limit: ${path}`);
      const prefix = pack === "persona" ? "" : `library/${pack}/`;
      const entries = archived ? readBedrockArchive(bytes) : new Map([[path, bytes]]);
      for (const [name, sourceBytes] of entries) {
        const key = prefix + (archived ? `${logical}/${name}` : name);
        if (!validPath(key)) throw new Error("Invalid Bedrock asset path");
        // UI definitions and font data have their own required, independently verified core bundle.
        // Ignore archive placeholders and unsupported source formats rather than publish empty assets.
        if (pack !== "persona" && !/\.(json|material|lang|fsb|ogg|wav|png|jpe?g|tga)$/u.test(name))
          continue;
        if (sourceBytes.length === 0) continue;
        // Native materials allow comments and trailing commas; Gson's object reader does not.
        // FSB5 banks become Opus at about half their FADPCM size. The add-on keeps the .fsb path,
        // so sound definitions resolve unchanged, and selects the decoder from the file signature.
        const contents = name.endsWith(".material")
          ? Buffer.from(`${JSON.stringify(JSON5.parse(sourceBytes.toString("utf8")))}\n`)
          : name.endsWith(".fsb")
            ? encodeOpusSound(decodeSoundBank(sourceBytes))
            : sourceBytes;
        const previous = files.get(key);
        if (previous && !previous.equals(contents))
          throw new Error(`Conflicting Bedrock assets: ${key}`);
        if (!previous) expandedBytes += contents.length;
        if (expandedBytes > totalLimit || files.size >= 32_768)
          throw new Error("Bedrock bundle exceeds limits");
        files.set(key, contents);
      }
    }
  }
  // Native attachables outside resource packs form the lowest-priority vanilla layer.
  // A resource-pack definition for the same identifier must retain precedence.
  const attachableIdentifiers = new Set<string>();
  for (const [path, bytes] of files) {
    if (path.startsWith("library/") && path.includes("/attachables/") && path.endsWith(".json")) {
      const identifier = attachableIdentifier(bytes);
      if (identifier) attachableIdentifiers.add(identifier);
    }
  }
  const definitions = join(game, "data", "definitions", "attachables");
  const definitionsStat = await lstat(definitions).catch(() => null);
  if (definitionsStat?.isSymbolicLink())
    throw new Error("Bedrock attachable definitions contain a symbolic link");
  if (definitionsStat?.isDirectory())
    for await (const original of walk(definitions)) {
      const path = relative(definitions, original).replaceAll("\\", "/");
      if (!path.endsWith(".json")) continue;
      const bytes = await readFile(original);
      if (bytes.length > fileLimit) throw new Error(`Bedrock asset exceeds file limit: ${path}`);
      const identifier = attachableIdentifier(bytes);
      if (!identifier || attachableIdentifiers.has(identifier)) continue;
      const key = `library/vanilla_base/attachables/definitions/${path}`;
      if (!validPath(key) || files.has(key))
        throw new Error("Invalid built-in attachable definition path");
      expandedBytes += bytes.length;
      if (expandedBytes > totalLimit || files.size >= 32_768)
        throw new Error("Bedrock bundle exceeds limits");
      files.set(key, bytes);
      attachableIdentifiers.add(identifier);
    }
  const staging = `${destination}.staging`;
  await rm(staging, { force: true, recursive: true });
  await mkdir(staging, { recursive: true });
  const archives = await writeArchives(files, staging);
  await writeFile(
    join(staging, "manifest.json"),
    `${JSON.stringify({ format: 1, version, protocolVersion, files: files.size, expandedBytes, archives }, null, 2)}\n`,
  );
  await writeFile(
    join(staging, "NOTICE.txt"),
    `Minecraft: Bedrock Edition ${version} built-in resource data.\nCopyright Mojang AB and Microsoft.\nExtracted from the installed game package. Material documents retain native fields and values in JSON syntax. FSB5 sound banks are re-encoded as 64 kbps Opus. Other file contents are unchanged.\n`,
  );
  await mkdir(dirname(destination), { recursive: true });
  await rm(destination, { force: true, recursive: true });
  await rename(staging, destination);
  return { files: files.size, expandedBytes, archives: archives.length };
}

if (import.meta.main) {
  const [game, version] = process.argv.slice(2);
  if (!game || !version)
    throw new Error("Usage: bun scripts/bundle-bedrock-assets.ts <game-directory> <version>");
  const destination = join(
    import.meta.dir,
    "..",
    "assets",
    "bedrock",
    version,
    "assets",
    "viafabricplus-bedrock",
    "builtin",
  );
  print(await bundleBedrockAssets(game, version, destination));
}
