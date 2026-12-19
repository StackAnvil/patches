import { constants, existsSync } from "node:fs";
import { copyFile, mkdir, readFile, readdir, rm, writeFile } from "node:fs/promises";
import { homedir } from "node:os";
import { basename, join } from "node:path";
import { Schema } from "effect";
import { parseJson } from "./guards.ts";
import { root } from "./model.ts";
import { withTestClientOptions } from "./client-options.ts";
import { clientArtifacts, javaTarget } from "./client-artifacts.ts";
import { execFileAsync as execute } from "./process.ts";
import { installProfiler } from "./integration/profiler.ts";

const InstalledModsSchema = Schema.Struct({ files: Schema.Array(Schema.String) });

const bundleRoot = join(root, ".stackanvil", "prism-bundle");
const prismHome = join(
  homedir(),
  ".var",
  "app",
  "org.prismlauncher.PrismLauncher",
  "data",
  "PrismLauncher",
  "instances",
);
/** The Prism instance that `bun run lab` installs into and launches. */
export const prismInstance =
  process.env["STACKANVIL_JAVA_INSTANCE"] ?? `StackAnvil ${javaTarget.minecraft}`;

async function prepareFiles(): Promise<{ directory: string; version: string }> {
  const { baseJar, addonJar, companionJar, version, loader } = await clientArtifacts();
  await rm(bundleRoot, { recursive: true, force: true });
  const modsDir = join(bundleRoot, "minecraft", "mods");
  await mkdir(modsDir, { recursive: true });
  await copyFile(baseJar, join(modsDir, basename(baseJar)), constants.COPYFILE_FICLONE);
  await copyFile(addonJar, join(modsDir, basename(addonJar)), constants.COPYFILE_FICLONE);
  await copyFile(companionJar, join(modsDir, basename(companionJar)), constants.COPYFILE_FICLONE);
  await writePrismMetadata(bundleRoot, `StackAnvil ${version}`, version, loader);
  return { directory: bundleRoot, version };
}

async function writePrismMetadata(
  directory: string,
  name: string,
  version: string,
  loader: string,
) {
  const lwjgl = "3.4.3";
  const pack = {
    components: [
      {
        cachedName: "LWJGL 3",
        cachedVersion: lwjgl,
        dependencyOnly: true,
        uid: "org.lwjgl3",
        version: lwjgl,
      },
      {
        cachedName: "Minecraft",
        cachedRequires: [{ suggests: lwjgl, uid: "org.lwjgl3" }],
        cachedVersion: version,
        important: true,
        uid: "net.minecraft",
        version,
      },
      {
        cachedName: "Intermediary Mappings",
        cachedRequires: [{ equals: version, uid: "net.minecraft" }],
        cachedVersion: version,
        dependencyOnly: true,
        uid: "net.fabricmc.intermediary",
        version,
      },
      {
        cachedName: "Fabric Loader",
        cachedRequires: [{ uid: "net.fabricmc.intermediary" }],
        cachedVersion: loader,
        uid: "net.fabricmc.fabric-loader",
        version: loader,
      },
    ],
    formatVersion: 1,
  };
  if (!loader)
    pack.components = pack.components.filter(
      (component) => !component.uid.startsWith("net.fabricmc."),
    );
  await writeFile(join(directory, "mmc-pack.json"), `${JSON.stringify(pack, null, 2)}\n`);
  await writeFile(
    join(directory, "instance.cfg"),
    `[General]\nConfigVersion=1.3\nInstanceType=OneSix\nAutomaticJava=true\nOverrideJavaLocation=false\nname=${name}\niconKey=default\n`,
  );
}

/** Install only Minecraft, with Fabric requested solely for a separate optimization modpack. */
export async function installStockPrism(prismRoot: string, name: string, fabric: boolean) {
  const directory = join(prismRoot, "instances", name);
  await mkdir(join(prismRoot, "instances"), { recursive: true, mode: 0o700 });
  await mkdir(directory, { mode: 0o700 });
  await mkdir(join(directory, "minecraft"), { mode: 0o700 });
  await writePrismMetadata(
    directory,
    name,
    javaTarget.minecraft,
    fabric ? javaTarget.fabricLoader : "",
  );
  await writeFile(
    join(directory, "minecraft", "options.txt"),
    withTestClientOptions("", [
      ["tutorialStep", "none"],
      ["gamma", "0.5"],
    ]),
  );
  await writeFile(join(directory, ".stackanvil-managed"), JSON.stringify({ files: [] }));
  return directory;
}

export async function bundlePrism(): Promise<string> {
  const { directory, version } = await prepareFiles();
  const output = join(root, "dist", "prism");
  await mkdir(output, { recursive: true });
  const file = join(output, `StackAnvil-${version}-Prism-Launcher_Config.zip`);
  await rm(file, { force: true });
  await execute("zip", ["-q", "-r", file, "instance.cfg", "mmc-pack.json", "minecraft"], {
    cwd: directory,
  });
  await execute("unzip", ["-tq", file]);
  return file;
}

/**
 * Prism passes each game JVM `-Djava.library.path=<data>/instances/<name>/natives`. Match that
 * whole path segment: one instance name can appear inside another, such as "StackAnvil
 * Integration 26.4.1" inside "Fabulously Optimized StackAnvil Integration 26.4.1".
 */
export function findPrismProcess(processes: string, instanceName: string): number | undefined {
  const natives = `/instances/${instanceName}/natives `;
  for (const line of processes.split("\n")) {
    const match = /^\s*(\d+)\s+(.+)$/u.exec(line);
    const args = match?.[2];
    if (args?.includes("org.prismlauncher.EntryPoint") && `${args} `.includes(natives))
      return Number(match?.[1]);
  }
  return undefined;
}

export async function prismProcess(instanceName: string): Promise<number | undefined> {
  const { stdout } = await execute("ps", ["-eo", "pid=,args="], { maxBuffer: 8 * 1024 * 1024 });
  return findPrismProcess(stdout, instanceName);
}

export async function installPrism(instanceName = prismInstance): Promise<string> {
  if (await prismProcess(instanceName))
    throw new Error(
      `Prism instance ${instanceName} is already running. Close it before changing its mods.`,
    );
  const { directory, version } = await prepareFiles();
  const destination = join(prismHome, instanceName);
  const marker = join(destination, ".stackanvil-managed");
  if (existsSync(destination) && !existsSync(marker)) {
    throw new Error(
      `Prism instance ${instanceName} already exists and is not managed by StackAnvil`,
    );
  }
  const mods = join(destination, "minecraft", "mods");
  await mkdir(mods, { recursive: true });
  const previous = existsSync(marker)
    ? parseJson(InstalledModsSchema, await readFile(marker, "utf8"))
    : { files: [] };
  for (const file of previous.files) {
    if (/^[A-Za-z0-9.+-]+\.jar$/u.test(file)) await rm(join(mods, file), { force: true });
  }
  const files = (await readdir(join(directory, "minecraft", "mods"))).filter((file) =>
    file.endsWith(".jar"),
  );
  for (const file of files) {
    const source = join(directory, "minecraft", "mods", file);
    await copyFile(source, join(mods, file), constants.COPYFILE_FICLONE);
  }
  await copyFile(join(directory, "mmc-pack.json"), join(destination, "mmc-pack.json"));
  if (!existsSync(join(destination, "instance.cfg"))) {
    await copyFile(join(directory, "instance.cfg"), join(destination, "instance.cfg"));
  }
  const optionsFile = join(destination, "minecraft", "options.txt");
  const options = existsSync(optionsFile) ? await readFile(optionsFile, "utf8") : "";
  await writeFile(optionsFile, withTestClientOptions(options));
  await writeFile(marker, `${JSON.stringify({ version, files }, null, 2)}\n`);
  // Test clients only. Release bundles come from prepareFiles and stay without the profiler.
  await installProfiler(join(destination, "minecraft"));
  return destination;
}
