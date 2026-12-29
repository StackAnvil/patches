import { createHash } from "node:crypto";
import { existsSync, readFileSync } from "node:fs";
import { mkdir, mkdtemp, readFile, rename, rm, stat, writeFile } from "node:fs/promises";
import { dirname, join, resolve } from "node:path";
import { Number as Num, Schema } from "effect";
import { zipEntries } from "./zip.ts";
import { isOneOf, parseJson } from "./guards.ts";
import { print } from "./output.ts";

export const oreUiShaperResource = "assets/viafabricplus-bedrock/oreui-shaper";
export const oreUiShaperPlatforms = [
  "linux-x64",
  "linux-arm64",
  "windows-x64",
  "windows-arm64",
  "macos-x64",
  "macos-arm64",
] as const;
export type OreUiShaperPlatform = (typeof oreUiShaperPlatforms)[number];

const repository = dirname(import.meta.dirname);
const sha256 = (bytes: Buffer) => createHash("sha256").update(bytes).digest("hex");

const ShaperManifestSchema = Schema.Struct({
  format: Schema.Finite,
  engine: Schema.String,
  version: Schema.String,
  target: Schema.String,
  platform: Schema.String,
  architecture: Schema.String,
  sourceSha256: Schema.String,
  patchSha256: Schema.String,
  library: Schema.String,
  sha256: Schema.String,
});
const isShaperManifest = Schema.is(ShaperManifestSchema);
const ShaperSourceSchema = Schema.Struct({
  version: Schema.String,
  sha256: Schema.String,
  patchSha256: Schema.String,
  mavenRepository: Schema.String,
  oreUiVersion: Schema.String,
  jarSha256: Schema.String,
});

/** Check the native file itself so a mislabeled resource cannot select another architecture. */
export function verifyOreUiShaperBinary(bytes: Buffer, target: OreUiShaperPlatform): void {
  const [platform, architecture] = target.split("-");
  const arm = architecture === "arm64";
  let matches = false;
  if (platform === "linux") {
    matches =
      bytes.length >= 64 &&
      bytes.subarray(0, 4).equals(Buffer.from([127, 69, 76, 70])) &&
      bytes[4] === 2 &&
      bytes[5] === 1 &&
      bytes.readUInt16LE(16) === 3 &&
      bytes.readUInt16LE(18) === (arm ? 183 : 62);
  } else if (platform === "windows") {
    if (bytes.length >= 64 && bytes.readUInt16LE(0) === 0x5a_4d) {
      const pe = bytes.readUInt32LE(60);
      matches =
        Num.between(pe, { minimum: 64, maximum: bytes.length - 26 }) &&
        bytes.readUInt32LE(pe) === 0x45_50 &&
        bytes.readUInt16LE(pe + 4) === (arm ? 0xaa_64 : 0x86_64) &&
        (bytes.readUInt16LE(pe + 22) & 0x20_00) !== 0 &&
        bytes.readUInt16LE(pe + 24) === 0x2_0b;
    }
  } else if (platform === "macos") {
    matches =
      bytes.length >= 32 &&
      bytes.readUInt32LE(0) === 0xfe_ed_fa_cf &&
      bytes.readUInt32LE(4) === (arm ? 0x1_00_00_0c : 0x1_00_00_07) &&
      bytes.readUInt32LE(12) === 6;
  }
  if (!matches) throw new Error(`OreUI shaper binary does not match ${target}`);
}

/** Validate one CMake installation before it can enter an add-on resource bundle. */
export async function verifyOreUiShaper(
  directory: string,
  target: OreUiShaperPlatform,
  sourceDirectory = join(repository, "native", "oreui-shaper"),
): Promise<void> {
  if (!oreUiShaperPlatforms.includes(target)) throw new Error("Unknown OreUI shaper platform");
  const resource = join(directory, oreUiShaperResource, target);
  const manifestPath = join(resource, "manifest.json");
  if ((await stat(manifestPath)).size > 8192) throw new Error("Oversized OreUI shaper manifest");
  const manifest: unknown = JSON.parse(await readFile(manifestPath, "utf8"));
  const source = parseJson(
    ShaperSourceSchema,
    await readFile(join(sourceDirectory, "source.json"), "utf8"),
  );
  const [platform, architecture] = target.split("-");
  const library =
    platform === "windows"
      ? "stackanvil_oreui_harfbuzz.dll"
      : platform === "macos"
        ? "libstackanvil_oreui_harfbuzz.dylib"
        : "libstackanvil_oreui_harfbuzz.so";
  if (
    !isShaperManifest(manifest) ||
    manifest.format !== 1 ||
    manifest.engine !== "HarfBuzz" ||
    manifest.version !== source.version ||
    manifest.target !== "Bedrock 1.26.60.5 OreUI" ||
    manifest.platform !== platform ||
    manifest.architecture !== architecture ||
    manifest.sourceSha256 !== source.sha256 ||
    manifest.patchSha256 !== source.patchSha256 ||
    manifest.library !== library ||
    !/^[0-9a-f]{64}$/u.test(manifest.sha256)
  )
    throw new Error(`Invalid OreUI shaper identity for ${target}`);
  const libraryPath = join(resource, library);
  const size = (await stat(libraryPath)).size;
  if (size === 0 || size > 16 * 1024 * 1024) throw new Error("Invalid OreUI shaper library size");
  const bytes = await readFile(libraryPath);
  if (sha256(bytes) !== manifest.sha256)
    throw new Error(`OreUI shaper checksum mismatch for ${target}`);
  verifyOreUiShaperBinary(bytes, target);
  if (
    !(await readFile(join(resource, "COPYING"))).equals(
      await readFile(join(sourceDirectory, "COPYING")),
    )
  )
    throw new Error(`Missing or changed HarfBuzz license for ${target}`);
}

/** The shaper platform this process runs on, or `undefined` when the add-on does not support it. */
export function hostOreUiShaperPlatform(
  platform: string = process.platform,
  architecture: string = process.arch,
): OreUiShaperPlatform | undefined {
  const system = { linux: "linux", win32: "windows", darwin: "macos" }[platform];
  const target = `${system}-${architecture}`;
  return isOneOf(oreUiShaperPlatforms, target) ? target : undefined;
}

/** CI and release builds must embed every platform. Local builds may embed only the host's engine. */
const requireAllOreUiShapers = () => process.env["STACKANVIL_REQUIRE_ALL_OREUI_SHAPERS"] === "1";

export function oreUiShaperDirectory(repositoryRoot = repository): string {
  const override = process.env["STACKANVIL_OREUI_SHAPER_RESOURCES"];
  if (override) return override;
  const source = join(repositoryRoot, "native", "oreui-shaper", "source.json");
  const pin = parseJson(ShaperSourceSchema, readFileSync(source, "utf8"));
  return join(repositoryRoot, ".stackanvil", "tools", `oreui-shaper-${pin.jarSha256}`);
}

interface ShaperSelection {
  /** Require all six platforms instead of the host platform. */
  all?: boolean;
  host?: OreUiShaperPlatform | undefined;
}

/** Select and verify every installed engine. A local build needs only the host's engine. */
export async function selectOreUiShapers(
  directory: string,
  sourceDirectory = join(repository, "native", "oreui-shaper"),
  { all = requireAllOreUiShapers(), host = hostOreUiShaperPlatform() }: ShaperSelection = {},
): Promise<OreUiShaperPlatform[]> {
  const installed = oreUiShaperPlatforms.filter((target) =>
    existsSync(join(directory, oreUiShaperResource, target, "manifest.json")),
  );
  if (all) {
    const missing = oreUiShaperPlatforms.filter((target) => !installed.includes(target));
    if (missing.length > 0)
      throw new Error(
        `OreUI shaper resources are missing for ${missing.join(", ")} in ${resolve(directory)}. ` +
          "Run `bun run shaper install` or set STACKANVIL_OREUI_SHAPER_RESOURCES. " +
          "See native/oreui-shaper/README.md.",
      );
  } else if (!host) {
    throw new Error(
      `The OreUI shaper does not support ${process.platform}-${process.arch}. ` +
        "Set STACKANVIL_REQUIRE_ALL_OREUI_SHAPERS=1 to package the six published engines.",
    );
  } else if (!installed.includes(host)) {
    throw new Error(
      `OreUI shaper resources are missing for ${host} in ${resolve(directory)}. ` +
        "Run `bun run shaper install`, or set STACKANVIL_OREUI_SHAPER_RESOURCES. See native/oreui-shaper/README.md.",
    );
  }
  await Promise.all(
    installed.map((target) => verifyOreUiShaper(directory, target, sourceDirectory)),
  );
  return installed;
}

/** Gradle embeds every verified engine in the directory. */
export async function oreUiShaperArguments(
  id: string,
  directory: string,
  sourceDirectory = join(repository, "native", "oreui-shaper"),
  selection: ShaperSelection = {},
): Promise<string[]> {
  if (id !== "viafabricplus-bedrock") return [];
  const installed = await selectOreUiShapers(directory, sourceDirectory, selection);
  if (installed.length < oreUiShaperPlatforms.length)
    print(
      `The add-on embeds the OreUI shaper only for ${installed.join(", ")}. ` +
        "It cannot shape OreUI text on other platforms.",
    );
  return [`-PbedrockOreUiShaper=${resolve(directory)}`];
}

/** Catch dropped resources or a stale Gradle output before publishing the JAR. */
export async function verifyEmbeddedOreUiShaper(
  artifact: string,
  directory: string,
  sourceDirectory = join(repository, "native", "oreui-shaper"),
  selection: ShaperSelection = {},
): Promise<void> {
  const installed = await selectOreUiShapers(directory, sourceDirectory, selection);
  const entries = zipEntries(await readFile(artifact));
  const expected = new Set<string>();
  for (const target of installed) {
    const resource = `${oreUiShaperResource}/${target}`;
    const manifest = parseJson(
      ShaperManifestSchema,
      await readFile(join(directory, resource, "manifest.json"), "utf8"),
    );
    for (const file of ["manifest.json", "COPYING", manifest.library]) {
      const name = `${resource}/${file}`;
      expected.add(name);
      const embedded = entries.get(name)?.();
      if (!embedded || !embedded.equals(await readFile(join(directory, name))))
        throw new Error(`Add-on did not embed the verified OreUI shaper resource: ${name}`);
    }
  }
  for (const [name, read] of entries) {
    if (!name.startsWith(`${oreUiShaperResource}/`)) continue;
    if (name.endsWith("/") && read().length === 0) continue;
    if (!expected.has(name)) throw new Error(`Unexpected embedded OreUI shaper resource: ${name}`);
  }
}

/** Extract only known engine files. Never use a path supplied by a manifest. */
export async function restoreOreUi(
  artifact: string | Buffer,
  directory: string,
  sourceDirectory = join(repository, "native", "oreui-shaper"),
): Promise<void> {
  const entries = zipEntries(typeof artifact === "string" ? await readFile(artifact) : artifact);
  const libraries = {
    windows: "stackanvil_oreui_harfbuzz.dll",
    macos: "libstackanvil_oreui_harfbuzz.dylib",
    linux: "libstackanvil_oreui_harfbuzz.so",
  };
  for (const target of oreUiShaperPlatforms) {
    const resource = `${oreUiShaperResource}/${target}`;
    const library = target.startsWith("windows-")
      ? libraries.windows
      : target.startsWith("macos-")
        ? libraries.macos
        : libraries.linux;
    await mkdir(join(directory, resource), { recursive: true });
    for (const file of ["manifest.json", "COPYING", library]) {
      const name = `${resource}/${file}`;
      const read = entries.get(name);
      if (!read) throw new Error(`Missing released resource: ${name}`);
      await writeFile(join(directory, name), read(16 * 1024 * 1024), { flag: "wx" });
    }
    await verifyOreUiShaper(directory, target, sourceDirectory);
  }
}

/** Verify the complete download before extracting any native code. */
export async function installOreUiShaper(
  directory: string,
  source = join(repository, "native", "oreui-shaper"),
  fetcher: typeof fetch = fetch,
): Promise<void> {
  const pin = parseJson(ShaperSourceSchema, await readFile(join(source, "source.json"), "utf8"));
  const version = pin.oreUiVersion;
  const url = `${pin.mavenRepository}net/pistonmaster/stackanvil/oreui-native/${version}/oreui-native-${version}.jar`;
  const response = await fetcher(url);
  if (!response.ok) throw new Error(`Could not download ${url}: HTTP ${response.status}`);
  const bytes = Buffer.from(await response.arrayBuffer());
  if (sha256(bytes) !== pin.jarSha256)
    throw new Error(`OreUI native JAR checksum mismatch for ${version}`);
  await mkdir(dirname(directory), { recursive: true });
  const temp = await mkdtemp(join(dirname(directory), ".oreui-"));
  try {
    const engines = join(temp, "engines");
    await restoreOreUi(bytes, engines, source);
    await rename(engines, directory);
  } finally {
    await rm(temp, { recursive: true, force: true });
  }
}

export async function prepareOreUiShaper(
  id: string,
  repositoryRoot = repository,
): Promise<string[]> {
  if (id !== "viafabricplus-bedrock") return [];
  const directory = oreUiShaperDirectory(repositoryRoot);
  const source = join(repositoryRoot, "native", "oreui-shaper");
  if (!process.env["STACKANVIL_OREUI_SHAPER_RESOURCES"] && !existsSync(directory)) {
    await installOreUiShaper(directory, source);
  }
  return oreUiShaperArguments(id, directory, source);
}
