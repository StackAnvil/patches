import { copyFile, mkdir, readFile, readdir, rm, writeFile } from "node:fs/promises";
import { basename, delimiter, join } from "node:path";
import { createHash } from "node:crypto";
import { constants, existsSync, readFileSync } from "node:fs";
import { homedir } from "node:os";
import { Effect, Record as EffectRecord, Schema } from "effect";
import { parseJson, encodeIndentedJson, optionalEnv, required } from "./guards.ts";
import { cubeModuleNames } from "./artifact-names.ts";
import { cubeConverterTarget, cubeSource, type CubeTarget } from "./cubeconverter.ts";
import { buildOrder, buildTargets } from "./dependencies.ts";
import { fabricForPr, getTarget, getTargets, listArtifacts, root, type Target } from "./model.ts";
import { command, scratchEnvironment } from "./process.ts";
import { StackError, sync, workdir } from "./stack.ts";
import { prepareViaFabricPlus } from "./viafabricplus.ts";
import { installLibDataChannel, readLibDataChannelPin } from "./libdatachannel.ts";
import { verifyBuiltinUi, verifyEmbeddedBuiltinUi, builtinUiResource } from "./bedrock-ui.ts";
import {
  builtinOreUiResource,
  verifyBuiltinOreUi,
  verifyEmbeddedBuiltinOreUi,
} from "./bedrock-oreui.ts";
import {
  prepareSharedAddOnAssets,
  verifyBuiltinAssets,
  verifyEmbeddedBuiltinAssets,
  builtinAssetsResource,
} from "./bedrock-assets.ts";

import { prepareBuiltinImages, verifyEmbeddedBuiltinImages } from "./bedrock-images.ts";
import {
  oreUiShaperDirectory,
  prepareOreUiShaper,
  verifyEmbeddedOreUiShaper,
} from "./oreui-shaper.ts";
import { print } from "./output.ts";
import { companionProject } from "./client-artifacts.ts";

interface Coordinates {
  group: string;
  artifact: string;
  version: string;
}

const localRepo = join(root, ".stackanvil", "maven");

const javaExecutable = process.platform === "win32" ? "java.exe" : "java";

const BedrockAssetsSchema = Schema.Struct({ version: Schema.String });

const builtinImagesPath = (repository: string, version: string) =>
  join(repository, ".stackanvil", "builtin-images", version, "builtin_images.zip.xz");
const sharedAddOnAssetsPath = (repository: string, version: string) =>
  join(repository, ".stackanvil", "addon-assets", version);

/**
 * Resource arguments for a target build. A full-stack add-on build shares the core UI and images
 * with its nested ViaBedrock JAR. A PR build keeps the self-contained library, because upstream
 * ViaBedrock does not carry those bundles.
 */
export async function builtinAssetArguments(
  id: string,
  repository = root,
  { shareCoreResources = false } = {},
): Promise<string[]> {
  if (id !== "viafabricplus-bedrock" && id !== "viabedrock") return [];
  const { version } = parseJson(
    BedrockAssetsSchema,
    await readFile(join(repository, "bedrock-assets.json"), "utf8"),
  );
  if (!/^\d+\.\d+\.\d+\.\d+$/u.test(version))
    throw new Error("Invalid bundled Bedrock asset version");
  const directory = join(repository, "assets", "bedrock", version);
  if (id === "viabedrock") {
    const bundle = join(directory, "assets", "viabedrock", "builtin_ui.zip");
    if (!existsSync(bundle)) throw new Error(`Bundled Bedrock UI is missing for ${version}`);
    const path = await verifyBuiltinUi(bundle, version);
    const images = await prepareBuiltinImages(
      join(directory, builtinAssetsResource),
      version,
      builtinImagesPath(repository, version),
      path,
    );
    return [`-PbedrockBuiltinUi=${path}`, `-PbedrockBuiltinImages=${images}`];
  }
  await verifyBuiltinAssets(join(directory, builtinAssetsResource), version);
  await verifyBuiltinOreUi(join(directory, builtinOreUiResource), version);
  if (!shareCoreResources) return [`-PbedrockBuiltinAssets=${directory}`];
  const images = await prepareBuiltinImages(
    join(directory, builtinAssetsResource),
    version,
    builtinImagesPath(repository, version),
    await verifyBuiltinUi(join(directory, builtinUiResource), version),
  );
  const shared = await prepareSharedAddOnAssets(
    directory,
    version,
    images,
    sharedAddOnAssetsPath(repository, version),
  );
  return [`-PbedrockBuiltinAssets=${shared}`];
}

/** Read the major version from a JDK home's release file. */
async function jdkVersion(home: string): Promise<string | undefined> {
  if (!existsSync(join(home, "bin", javaExecutable))) return undefined;
  const release = await readFile(join(home, "release"), "utf8").catch(() => "");
  // Java 8 reports 1.8.0_x; later releases start with their major version.
  return /^JAVA_VERSION="(?:1\.)?(\d+)/mu.exec(release)?.[1];
}

async function javaHome(version: string): Promise<string> {
  for (const variable of [`STACKANVIL_JAVA_${version}`, `JAVA_HOME_${version}_X64`]) {
    const path = process.env[variable];
    if (!path) continue;
    const found = await jdkVersion(path);
    if (found !== version)
      throw new Error(
        `${variable} must name a Java ${version} JDK home, but ${path} ${found ? `is Java ${found}` : `is not a JDK home with bin/${javaExecutable} and a release file`}.`,
      );
    return path;
  }
  const candidates = [join("/usr/lib/jvm", `java-${version}-openjdk`)];
  const gradleJdks = join(homedir(), ".gradle", "jdks");
  if (existsSync(gradleJdks)) {
    for (const entry of await readdir(gradleJdks)) {
      if (entry.includes(`-${version}-`)) candidates.push(join(gradleJdks, entry));
    }
  }
  const host = process.env["JAVA_HOME"];
  if (host) candidates.push(host);
  for (const candidate of candidates) {
    if ((await jdkVersion(candidate)) === version) return candidate;
  }
  throw new Error(`Java ${version} is missing. Set STACKANVIL_JAVA_${version} to a JDK home.`);
}

/**
 * Splits JVM options the way the Windows Java launcher parses the command line that `gradlew.bat`
 * builds from `%JAVA_OPTS%`: whitespace separates arguments outside quotes, `2n` backslashes before
 * a quote become `n` and toggle quoting, and `2n + 1` backslashes before a quote become `n` and a
 * literal quote. Other backslashes are literal.
 */
function windowsArguments(text: string | undefined): string[] {
  if (!text) return [];
  const args: string[] = [];
  let current = "";
  let started = false;
  let quoted = false;
  for (let index = 0; index < text.length; index++) {
    const character = text[index] ?? "";
    if (character === "\\") {
      let backslashes = 0;
      while (text[index] === "\\") {
        backslashes++;
        index++;
      }
      if (text[index] === '"') {
        current += "\\".repeat(Math.floor(backslashes / 2));
        if (backslashes % 2 === 1) current += '"';
        else quoted = !quoted;
      } else {
        current += "\\".repeat(backslashes);
        index--;
      }
      started = true;
    } else if (character === '"') {
      quoted = !quoted;
      started = true;
    } else if (!quoted && /\s/u.test(character)) {
      if (started) args.push(current);
      current = "";
      started = false;
    } else {
      current += character;
      started = true;
    }
  }
  if (started) args.push(current);
  return args;
}

/** The checkout's own `DEFAULT_JVM_OPTS`, or the options Gradle's wrapper script ships with. */
function wrapperDefaultJvmOptions(directory: string): string[] {
  const script = join(directory, "gradlew.bat");
  if (existsSync(script)) {
    const line = /^set DEFAULT_JVM_OPTS=(.*)$/mu.exec(readFileSync(script, "utf8"));
    if (line) return windowsArguments(line[1]?.trim());
  }
  return ["-Xmx64m", "-Xms64m"];
}

/**
 * The Gradle wrapper command for a checkout. Windows cannot execute `gradlew.bat` without a
 * shell, and `cmd.exe` expands `%NAME%` in paths and arguments before Gradle sees them. Launch
 * the checked-in wrapper JAR with the target JDK instead, passing every argument literally.
 * Like `gradlew.bat`, it passes the checkout's `DEFAULT_JVM_OPTS`, then `JAVA_OPTS` and
 * `GRADLE_OPTS`. The wrapper JAR keeps its own `gradle/wrapper` layout in each target checkout.
 */
export function gradleCommand(
  args: string[],
  directory: string,
  environment: NodeJS.ProcessEnv = process.env,
  platform: string = process.platform,
): { program: string; args: string[] } {
  if (platform !== "win32") return { program: "bash", args: ["./gradlew", ...args] };
  // gradlew.bat strips quotes from JAVA_HOME before locating java.exe.
  const home = environment["JAVA_HOME"]?.replaceAll('"', "");
  if (!home) throw new Error("JAVA_HOME is required to launch the Gradle wrapper on Windows");
  const wrapper = join(directory, "gradle", "wrapper", "gradle-wrapper.jar");
  if (!existsSync(wrapper)) throw new Error(`The Gradle wrapper JAR is missing from ${directory}`);
  return {
    program: join(home, "bin", "java.exe"),
    args: [
      ...wrapperDefaultJvmOptions(directory),
      ...windowsArguments(environment["JAVA_OPTS"]),
      ...windowsArguments(environment["GRADLE_OPTS"]),
      "-Dorg.gradle.appname=gradlew",
      "-classpath",
      wrapper,
      "org.gradle.wrapper.GradleWrapperMain",
      ...args,
    ],
  };
}

export async function buildEnvironment(version: string): Promise<NodeJS.ProcessEnv> {
  const jdk = await javaHome(version);
  const javaBin = join(jdk, "bin");
  // Windows spells the variable `Path`; replace that key instead of adding a second one.
  const pathKey =
    EffectRecord.keys<string, string | undefined>(process.env).find(
      (key) => key.toUpperCase() === "PATH",
    ) ?? "PATH";
  const hostPath = process.env[pathKey];
  return {
    ...scratchEnvironment(),
    JAVA_HOME: jdk,
    [pathKey]: hostPath ? `${javaBin}${delimiter}${hostPath}` : javaBin,
  };
}

export const sharedBedrockLibraries = [
  "nethernet",
  "bedrock-camera",
  "bedrock-movement",
  "bedrock-forms",
  "bedrock-environment",
  "bedrock-blocks",
  "bedrock-inventory",
  "bedrock-maps",
  "bedrock-palettes",
  "bedrock-biomes",
  "bedrock-molang",
  "bedrock-items",
  "bedrock-bridge",
  "bedrock-creative",
  "bedrock-cooking",
  "bedrock-pack-conversion",
  "bedrock-blob-cache",
  "bedrock-containers",
  "bedrock-resource-packs",
  "bedrock-actors",
  "bedrock-animation",
  "bedrock-chunks",
  "bedrock-structures",
  "bedrock-dialogue",
  "bedrock-skins",
  "bedrock-audio",
  "bedrock-assets",
  "bedrock-shapes",
  "bedrock-text",
  "bedrock-commands",
  "bedrock-lighting",
  "bedrock-fonts",
  "bedrock-hud",
  "bedrock-crafting",
  "json-ui",
];

function libraryArguments(repository: string, id: string): string[] {
  const libraries =
    id === "viafabricplus-bedrock"
      ? [
          ...sharedBedrockLibraries,
          "bedrock-realms",
          "bedrock-servers",
          "bedrock-replay",
          "bedrock-social",
          "bedrock-models",
          "bedrock-interactions",
          "bedrock-party",
          "bedrock-emotes",
          "bedrock-marketplace",
          "bedrock-particles",
          "persona",
          "oreui",
        ]
      : id === "viabedrock"
        ? sharedBedrockLibraries
        : [];
  return [
    ...libraries.flatMap((name) => ["--include-build", join(repository, "libs", name)]),
    ...libraries.flatMap((name) =>
      name === "oreui"
        ? [":oreui:oreui-core:check", ":oreui:oreui-minecraft:check"]
        : [`:${name}:check`],
    ),
  ];
}

type BuildTarget = Target | CubeTarget;
interface BuildInputs {
  target: BuildTarget;
  environment: NodeJS.ProcessEnv;
  gradleArguments: string[];
}

/**
 * Check every JDK and bundled resource before the first Gradle build, so a missing add-on input
 * cannot fail after the earlier targets have built. Report every problem at once.
 */
export async function prepareBuildInputs(
  order: readonly string[],
  targets: Record<string, Target>,
  repository = root,
): Promise<Map<string, BuildInputs>> {
  const inputs = new Map<string, BuildInputs>();
  const problems = new Set<string>();
  const report = (error: unknown) => {
    problems.add(error instanceof Error ? error.message : String(error));
    return undefined;
  };
  // Check targets one at a time because the bundled asset checks read large archives.
  for (const id of order) {
    const target =
      id === "cubeconverter"
        ? await cubeConverterTarget(repository)
        : required(targets[id], `The ${id} target`);
    const environment = await buildEnvironment(target.java).catch(report);
    // Only the add-on's setup patch embeds the shaper, so PR builds do not need it.
    // Use this checkout (or the committed verification snapshot) for the composite build.
    const shaperArguments = await prepareOreUiShaper(id, repository).catch(report);
    const assetArguments = await builtinAssetArguments(id, repository, {
      shareCoreResources: true,
    }).catch(report);
    if (environment && shaperArguments && assetArguments)
      inputs.set(id, {
        target,
        environment,
        gradleArguments: [
          ...(id === "cubeconverter"
            ? ["--init-script", join(repository, "cubeconverter.init.gradle")]
            : []),
          ...assetArguments,
          ...shaperArguments,
          ...libraryArguments(repository, id),
        ],
      });
  }
  if (problems.size > 0)
    throw new Error(
      ["Build inputs are not ready:", ...[...problems].map((problem) => `- ${problem}`)].join("\n"),
    );
  return inputs;
}

function pomValue(pom: string, tag: string): string {
  const value = new RegExp(`<${tag}>([^<]+)</${tag}>`, "u").exec(pom)?.[1];
  if (!value) throw new Error(`Generated POM has no ${tag}`);
  return value;
}

function coordinates(pom: string): Coordinates {
  return {
    group: pomValue(pom, "groupId"),
    artifact: pomValue(pom, "artifactId"),
    version: pomValue(pom, "version"),
  };
}

function artifactProjectDirectory(dir: string, project?: string): string {
  if (!project) return dir;
  if (!/^:[a-zA-Z0-9_-]+(?::[a-zA-Z0-9_-]+)*$/u.test(project)) {
    throw new Error(`Invalid Gradle artifact project: ${project}`);
  }
  return join(dir, ...project.slice(1).split(":"));
}

export async function readBuildArtifact(
  dir: string,
  target: Pick<Target, "publication" | "artifactProject">,
) {
  const directory = artifactProjectDirectory(dir, target.artifactProject);
  const artifacts = await listArtifacts(directory);
  const [artifact] = artifacts;
  if (artifact === undefined || artifacts.length !== 1) {
    throw new Error(`Expected one distributable JAR in ${directory}, found ${artifacts.length}`);
  }
  const publication = target.publication.charAt(0).toLowerCase() + target.publication.slice(1);
  const pom = await readFile(
    join(directory, "build", "publications", publication, "pom-default.xml"),
    "utf8",
  );
  return { artifact, pom, coordinate: coordinates(pom) };
}

async function publishLocal(
  artifact: string,
  pom: string,
  coordinate: Coordinates,
  repo = localRepo,
): Promise<void> {
  const directory = join(
    repo,
    ...coordinate.group.split("."),
    coordinate.artifact,
    coordinate.version,
  );
  await mkdir(directory, { recursive: true });
  const stem = `${coordinate.artifact}-${coordinate.version}`;
  await copyFile(artifact, join(directory, `${stem}.jar`), constants.COPYFILE_FICLONE);
  await writeFile(join(directory, `${stem}.pom`), pom);
}

const cubeModules = (directory: string) =>
  cubeModuleNames.filter((name) => existsSync(join(directory, name, "build.gradle")));

/** Include the exact library files used by downstream builds in the release evidence. */
export async function collectCubeModules(
  directory: string,
  repo: string,
  output: string,
  version: string,
) {
  const modules = [];
  for (const name of cubeModules(directory)) {
    const source = join(repo, "org", "oryxel", "cube", name, version);
    const stem = `${name}-${version}`;
    const file = `${stem}.jar`;
    const jar = await readFile(join(source, file));
    const pom = await readFile(join(source, `${stem}.pom`));
    const coordinate = coordinates(pom.toString("utf8"));
    if (
      coordinate.group !== "org.oryxel.cube" ||
      coordinate.artifact !== name ||
      coordinate.version !== version
    )
      throw new Error(`Mismatched CubeConverter module POM for ${stem}`);
    await mkdir(join(output, "maven"), { recursive: true });
    await writeFile(join(output, "maven", file), jar);
    await writeFile(join(output, "maven", `${stem}.pom`), pom);
    modules.push({
      name,
      file,
      sha256: createHash("sha256").update(jar).digest("hex"),
      pomSha256: createHash("sha256").update(pom).digest("hex"),
    });
  }
  return modules;
}

const runGradle = Effect.fn("runGradle")(function* (
  id: string,
  { target, environment, gradleArguments }: BuildInputs,
  built: Map<string, Coordinates>,
  buildId: string,
  dir: string,
  repo: string,
  tasks: string[],
  libDataChannelVersion?: string,
) {
  artifactProjectDirectory(dir, target.artifactProject);
  const viaFabricPlusVersion =
    id === "viafabricplus-bedrock" ? built.get("viafabricplus")?.version : undefined;
  if (id === "viafabricplus-bedrock" && !viaFabricPlusVersion) {
    return yield* StackError.make({
      message: "The Bedrock add-on needs a pinned ViaFabricPlus artifact",
    });
  }
  const versionArgs = [`-PstackanvilSuffix=.${buildId}`];
  if (id !== "cubeconverter") {
    const property = "maven_version";
    const properties = yield* Effect.promise(() =>
      readFile(
        join(artifactProjectDirectory(dir, target.artifactProject), "gradle.properties"),
        "utf8",
      ),
    );
    const base = properties
      .split(/\r?\n/u)
      .find((line) => line.startsWith(`${property}=`))
      ?.slice(property.length + 1);
    if (!base?.endsWith("-StackAnvil"))
      return yield* StackError.make({ message: `Missing StackAnvil ${property} for ${id}` });
    versionArgs.push(`-P${property}=${base}.${buildId}`);
  }
  // Gradle also configures the root project when building its Fabric module.
  if (id === "viafabricplus-bedrock") {
    const cube = required(built.get("cubeconverter"), "The core CubeConverter dependency");
    versionArgs.push(`-PstackanvilCubeConverterVersion=${cube.version}`);
  }
  for (const dependency of target.dependsOn) {
    const coordinate = built.get(dependency);
    if (!coordinate) return yield* StackError.make({ message: `Missing build for ${dependency}` });
    const key = dependency === "cubeconverter" ? "CubeConverter" : "ViaBedrock";
    versionArgs.push(`-Pstackanvil${key}Version=${coordinate.version}`);
  }
  const gradle = gradleCommand(
    [
      "--no-daemon",
      "--stacktrace",
      `-PstackanvilMavenRepo=${repo}`,
      ...(viaFabricPlusVersion ? [`-PstackanvilViaFabricPlusVersion=${viaFabricPlusVersion}`] : []),
      ...(libDataChannelVersion
        ? [`-PstackanvilLibDataChannelVersion=${libDataChannelVersion}`]
        : []),
      ...versionArgs,
      ...gradleArguments,
      ...tasks,
      ...(id === "cubeconverter"
        ? cubeModules(dir).map((name) => `:${name}:publishMavenPublicationToStackAnvilRepository`)
        : []),
    ],
    dir,
    environment,
  );
  return yield* command(gradle.program, gradle.args, dir, environment);
});

const cleanTask = (target: BuildTarget) =>
  target.artifactProject && !("sha256" in target) ? `${target.artifactProject}:clean` : "clean";

const pomTask = (target: BuildTarget) =>
  `${target.artifactProject ?? ""}:generatePomFileFor${target.publication}Publication`;

const buildOne = Effect.fn("buildOne")(function* (
  id: string,
  input: BuildInputs,
  built: Map<string, Coordinates>,
  buildId: string,
  libDataChannelVersion?: string,
) {
  const { target } = input;
  const dir =
    "sha256" in target
      ? yield* cubeSource(root, target)
      : id === "viafabricplus-bedrock"
        ? workdir("viabedrock")
        : yield* sync(id);
  yield* runGradle(
    id,
    input,
    built,
    buildId,
    dir,
    localRepo,
    [cleanTask(target), target.buildTask, pomTask(target)],
    libDataChannelVersion,
  );
  const { artifact, pom, coordinate } = yield* Effect.promise(() => readBuildArtifact(dir, target));
  if (["viabedrock", "viafabricplus-bedrock", "viaproxy"].includes(id)) {
    const assetsText = yield* Effect.promise(() =>
      readFile(join(root, "bedrock-assets.json"), "utf8"),
    );
    const { version } = parseJson(BedrockAssetsSchema, assetsText);
    yield* Effect.promise(() =>
      verifyEmbeddedBuiltinUi(
        artifact,
        id,
        join(root, "assets", "bedrock", version, builtinUiResource),
        version,
      ),
    );
    yield* Effect.promise(() =>
      verifyEmbeddedBuiltinImages(artifact, id, builtinImagesPath(root, version)),
    );
    if (id === "viafabricplus-bedrock") {
      yield* Effect.promise(() => verifyEmbeddedOreUiShaper(artifact, oreUiShaperDirectory()));
      yield* Effect.promise(() =>
        verifyEmbeddedBuiltinOreUi(
          artifact,
          join(root, "assets", "bedrock", version, builtinOreUiResource),
          version,
        ),
      );
      yield* Effect.promise(() =>
        verifyEmbeddedBuiltinAssets(
          artifact,
          join(sharedAddOnAssetsPath(root, version), builtinAssetsResource),
          version,
        ),
      );
    }
  }
  const name = basename(artifact);
  if (
    !coordinate.version.endsWith(`-StackAnvil.${buildId}`) ||
    !name.endsWith(`-${coordinate.version}.jar`)
  ) {
    return yield* StackError.make({
      message: `Expected ${name} and POM version ${coordinate.version} to identify StackAnvil.${buildId}`,
    });
  }
  const output = join(root, "dist", id);
  yield* Effect.promise(() => rm(output, { recursive: true, force: true }));
  yield* Effect.promise(() => mkdir(output, { recursive: true }));
  yield* Effect.promise(() => copyFile(artifact, join(output, name), constants.COPYFILE_FICLONE));
  yield* Effect.promise(() => writeFile(join(output, "pom.xml"), pom));
  yield* Effect.promise(() => publishLocal(artifact, pom, coordinate));
  const bytes = yield* Effect.promise(() => Bun.file(artifact).arrayBuffer());
  const auxiliaryArtifacts =
    id === "cubeconverter"
      ? yield* Effect.promise(() => collectCubeModules(dir, localRepo, output, coordinate.version))
      : [];
  const manifest = {
    target: id,
    upstream: target.upstream,
    baseSha: target.baseSha,
    ...("sha256" in target ? { sourceSha256: target.sha256 } : {}),
    coordinates: `${coordinate.group}:${coordinate.artifact}:${coordinate.version}`,
    dependencies: [
      ...target.dependsOn,
      ...(id === "viafabricplus-bedrock" ? ["viafabricplus"] : []),
    ].map((dependency) => ({ target: dependency, coordinates: built.get(dependency) })),
    artifacts: [
      { file: name, sha256: createHash("sha256").update(Buffer.from(bytes)).digest("hex") },
    ],
    auxiliaryArtifacts,
  };
  yield* Effect.promise(() =>
    writeFile(join(output, "manifest.json"), `${encodeIndentedJson(manifest)}\n`),
  );
  built.set(id, coordinate);
  return output;
});

/**
 * Builds the StackAnvil-owned Foundry companion mod after the add-on. It is repository source, not a patch target, and
 * compiles against the ViaFabricPlus and ViaBedrock builds from the same run.
 */
const buildCompanion = Effect.fn("buildCompanion")(function* (
  built: Map<string, Coordinates>,
  buildId: string,
) {
  const viaFabricPlus = built.get("viafabricplus");
  const viaBedrock = built.get("viabedrock");
  if (!viaFabricPlus || !viaBedrock)
    return yield* StackError.make({
      message: "The Foundry companion needs this run's ViaFabricPlus and ViaBedrock artifacts",
    });
  const directory = join(root, "mods", companionProject);
  const environment = yield* Effect.promise(() => buildEnvironment("25"));
  const gradle = gradleCommand(
    [
      "--no-daemon",
      "--stacktrace",
      `-PstackanvilMavenRepo=${localRepo}`,
      `-PstackanvilBuildId=${buildId}`,
      `-PstackanvilViaFabricPlusVersion=${viaFabricPlus.version}`,
      `-PstackanvilViaBedrockVersion=${viaBedrock.version}`,
      "clean",
      "build",
    ],
    directory,
    environment,
  );
  yield* command(gradle.program, gradle.args, directory, environment);
  const libs = join(directory, "build", "libs");
  const jars = (yield* Effect.promise(() => readdir(libs))).filter(
    (file) => file.endsWith(".jar") && !file.endsWith("-sources.jar"),
  );
  const [name] = jars;
  if (name === undefined || jars.length !== 1)
    return yield* StackError.make({
      message: `Expected one Foundry companion JAR in ${libs}, found ${jars.length}`,
    });
  const output = join(root, "dist", companionProject);
  yield* Effect.promise(() => rm(output, { recursive: true, force: true }));
  yield* Effect.promise(() => mkdir(output, { recursive: true }));
  yield* Effect.promise(() =>
    copyFile(join(libs, name), join(output, name), constants.COPYFILE_FICLONE),
  );
  const bytes = yield* Effect.promise(() => Bun.file(join(output, name)).arrayBuffer());
  const manifest = {
    target: companionProject,
    source: `mods/${companionProject}`,
    dependencies: [
      { target: "viafabricplus", coordinates: viaFabricPlus },
      { target: "viabedrock", coordinates: viaBedrock },
    ],
    artifacts: [
      { file: name, sha256: createHash("sha256").update(Buffer.from(bytes)).digest("hex") },
    ],
  };
  yield* Effect.promise(() =>
    writeFile(join(output, "manifest.json"), `${encodeIndentedJson(manifest)}\n`),
  );
  return output;
});

const prepareDependencies = Effect.fn("prepareDependencies")(function* (
  order: readonly string[],
  includeViaFabricPlus: boolean,
  directory: string,
) {
  const built = new Map<string, Coordinates>();
  if (includeViaFabricPlus) {
    print("Fetching pinned ViaFabricPlus Jenkins build");
    const { pin } = yield* Effect.promise(() => prepareViaFabricPlus(directory));
    built.set("viafabricplus", {
      group: "com.viaversion",
      artifact: "viafabricplus",
      version: pin.version,
    });
  }
  // The NetherNet natives come from the pinned release of the StackAnvil libdatachannel-java fork
  let libDataChannelVersion: string | undefined;
  if (order.includes("viabedrock") || order.includes("viafabricplus-bedrock")) {
    print("Fetching pinned libdatachannel-java release");
    const pin = yield* Effect.promise(() => readLibDataChannelPin(directory));
    yield* Effect.promise(() =>
      installLibDataChannel(join(directory, ".stackanvil", "maven"), pin),
    );
    libDataChannelVersion = pin.version;
  }
  return { built, libDataChannelVersion };
});

/** Gradle check runs tests and all source-set Checkstyle tasks where the plugin is installed. */
export async function prepareJavaChecks(
  order: string[],
  targets: Record<string, Target>,
  snapshot: string,
  buildId: string,
) {
  const inputs = await prepareBuildInputs(order, targets, snapshot);
  const repo = join(snapshot, ".stackanvil", "maven");
  const { built, libDataChannelVersion } = await Effect.runPromise(
    prepareDependencies(order, order.includes("viafabricplus-bedrock"), snapshot),
  );
  const check = async (id: string, dir: string) => {
    const input = required(inputs.get(id), id);
    const publish = [...inputs.values()].some(({ target }) => target.dependsOn.includes(id));
    const tasks = publish
      ? ["check", "assemble", pomTask(input.target)]
      : [input.target.artifactProject ? `${input.target.artifactProject}:check` : "check"];
    print(`Checking ${id} with Gradle`);
    await Effect.runPromise(
      runGradle(id, input, built, buildId, dir, repo, tasks, libDataChannelVersion),
    );
    if (publish) {
      const { artifact, pom, coordinate } = await readBuildArtifact(dir, input.target);
      await publishLocal(artifact, pom, coordinate, repo);
      built.set(id, coordinate);
    }
  };
  const cube = inputs.get("cubeconverter")?.target;
  if (cube && "sha256" in cube) {
    await cubeSource(snapshot, cube).pipe(
      Effect.flatMap((dir) => Effect.promise(() => check("cubeconverter", dir))),
      Effect.scoped,
      Effect.runPromise,
    );
  }
  return async (id: string, dir: string) => {
    await check(id, dir);
    if (targets[id]?.fabric && inputs.has("viafabricplus-bedrock"))
      await check("viafabricplus-bedrock", dir);
  };
}

export const build = Effect.fn("build")(function* (id: string) {
  const tag = yield* optionalEnv("STACKANVIL_RELEASE_TAG");
  if (tag !== undefined && !/^stack-v[a-zA-Z0-9][a-zA-Z0-9._-]*$/u.test(tag))
    return yield* StackError.make({ message: "Expected a StackAnvil release tag" });
  const buildId =
    tag?.slice("stack-v".length) ??
    (yield* command("git", ["rev-parse", "HEAD"], root)).slice(0, 8);
  const targets =
    id === "viafabricplus"
      ? undefined
      : yield* Effect.promise(async () => buildTargets(await getTargets()));
  const order = targets === undefined ? [] : buildOrder(targets, id);
  if (order.length > 0) print("Checking JDKs and bundled resources");
  const inputs = yield* Effect.promise(() => prepareBuildInputs(order, targets ?? {}));
  yield* Effect.promise(() => rm(localRepo, { recursive: true, force: true }));
  const includeViaFabricPlus = id === "viafabricplus" || order.includes("viafabricplus-bedrock");
  const { built, libDataChannelVersion } = yield* prepareDependencies(
    order,
    includeViaFabricPlus,
    root,
  );
  for (const [index, [target, input]] of [...inputs].entries()) {
    print(`Building ${target} (${index + 1}/${inputs.size})`);
    yield* Effect.scoped(buildOne(target, input, built, buildId, libDataChannelVersion));
  }
  const includeCompanion = order.includes("viafabricplus-bedrock");
  if (includeCompanion) {
    print(`Building ${companionProject}`);
    yield* buildCompanion(built, buildId);
  }
  return [
    ...(includeViaFabricPlus ? ["viafabricplus"] : []),
    ...order,
    ...(includeCompanion ? [companionProject] : []),
  ]
    .map((target) => join(root, "dist", target))
    .join("\n");
});

export const buildPr = Effect.fn("buildPr")(function* (id: string, patchFile?: string) {
  const target = yield* Effect.promise(() => getTarget(id));
  const fabric = yield* Effect.promise(() => fabricForPr(id, target, patchFile));
  const builtinAssets = yield* Effect.promise(() => builtinAssetArguments(id));
  if (fabric)
    builtinAssets.push(
      ...(yield* Effect.promise(() => builtinAssetArguments("viafabricplus-bedrock"))),
    );
  const environment = yield* Effect.promise(() => buildEnvironment(target.java));
  const dir = yield* sync(id, "pr", patchFile);
  const gradle = gradleCommand(
    ["--no-daemon", "--stacktrace", ...builtinAssets, cleanTask(target), target.buildTask],
    dir,
    environment,
  );
  yield* command(gradle.program, gradle.args, dir, environment);
  const artifacts = yield* Effect.promise(() =>
    listArtifacts(artifactProjectDirectory(dir, target.artifactProject)),
  );
  if (fabric) {
    const moduleArtifacts = yield* Effect.promise(() =>
      listArtifacts(artifactProjectDirectory(dir, fabric.artifactProject)),
    );
    if (moduleArtifacts.length === 0)
      return yield* StackError.make({ message: "No Fabric PR JAR found" });
    artifacts.push(...moduleArtifacts);
  }
  if (artifacts.length === 0)
    return yield* StackError.make({ message: `No PR JAR artifacts found for ${id}` });
  const output = patchFile
    ? join(root, "dist", "pr", id, patchFile.replace(/\.patch$/u, ""))
    : join(root, "dist", "pr", id);
  yield* Effect.promise(() => rm(output, { recursive: true, force: true }));
  yield* Effect.promise(() => mkdir(output, { recursive: true }));
  for (const artifact of artifacts)
    yield* Effect.promise(() =>
      copyFile(artifact, join(output, basename(artifact)), constants.COPYFILE_FICLONE),
    );
  const commit = yield* command("git", ["rev-parse", "HEAD"], dir);
  yield* Effect.promise(() =>
    writeFile(
      join(output, "manifest.json"),
      `${encodeIndentedJson({ target: id, upstream: target.upstream, baseSha: target.baseSha, featureCommit: commit })}\n`,
    ),
  );
  return output;
});
