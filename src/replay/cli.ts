import { launchUnderLease, nativeClientResource } from "../lab/lease.ts";
import { flatpakWaylandArguments } from "../lab/wayland.ts";
import { spawn, type ChildProcess } from "node:child_process";
import { closeSync, existsSync, openSync, readdirSync } from "node:fs";
import {
  chmod,
  cp,
  mkdir,
  mkdtemp,
  readFile,
  readdir,
  readlink,
  realpath,
  rm,
  symlink,
  writeFile,
} from "node:fs/promises";
import { homedir } from "node:os";
import { basename, dirname, join, relative, resolve, delimiter } from "node:path";
import { isIP } from "node:net";
import { gunzipSync } from "node:zlib";
import { Effect, Number as Num, Record, Schema } from "effect";
import { isRecord, JsonObjectSchema, parseJson, required } from "../guards.ts";
import { root } from "../model.ts";
import { artifact, javaTarget } from "../client-artifacts.ts";
import { pause, trapCancellation } from "./cancellation.ts";
import { writeReplayArtifactEvidence } from "./artifact-evidence.ts";
import { installModpack } from "../integration/modpack.ts";
import { installProfiler } from "../integration/profiler.ts";
import { tcpPortEffect } from "../integration/ports.ts";
import { findPrismProcess } from "../prism.ts";
import {
  configureShaders,
  graphicsFailures,
  installGraphicsProfile,
  integrationPrismNames,
  readGraphicsLock,
  type GraphicsProfile,
} from "../integration/graphics.ts";
import { activeDisplay, displayEnv, silentModuleArgs, stopDisplay } from "../lab/display.ts";
import { inspectJournal } from "./journal.ts";
import { prepareFormFixture, readFormFixturePlaybackSeconds } from "./form-fixture.ts";
import {
  enableReplayFlightRecording,
  replayBedrockSettings,
  isReplayPackCache,
  keepReplayPackCache,
  prepareReplayInstanceCleanup,
  seedReplayPackCache,
  prepareReplayPrismData,
  rebindReplayJavaConfig,
  validateReplayProfile,
} from "./java-profile.ts";
import { requireSessionOptions } from "./options.ts";
import { OwnedProcesses, requireOwnedSilentModule } from "./owned-processes.ts";
import {
  requireNativeOfflineReplay,
  requireNativeReplayProcessNamespaces,
  type NativeOfflineProof,
} from "./native-offline.ts";
import { prepareNativeReplayPrefix } from "./native-prefix.ts";
import { prepareNativeProfile } from "./native-profile.ts";
import {
  joinNativeServer,
  nativeRecordingServerName,
  removeNativeRecordingServers,
} from "./native-menu.ts";
import {
  cleanupReplaySession,
  requestReplayJavaStop,
  stopReplayJavaProcesses,
} from "./session-cleanup.ts";
import { hiveTarget, publicTarget, viaProxyTarget } from "./targets.ts";
import {
  clientSessionFailed,
  isControllerAudit,
  isRenderAudit,
  nativeSessionEnded,
  SceneFeaturesSchema,
  verifyRendering,
} from "./verification.ts";
import { withTestClientOptions } from "../client-options.ts";
import { print, printError } from "../output.ts";
import { execFileAsync as execute } from "../process.ts";

const privateRoot = join(root, ".stackanvil", "replay");
const servers = new Map<string, string>(
  Record.toEntries({
    // NetherNet HTTP signaling hosts. CubeCraft's certificate names only mco.cubecraft.net, and
    // geo.hivebedrock.cloud has no signaling listener.
    cubecraft: "mco.cubecraft.net:19132",
    hive: "nethernet.playhive.com:19132",
    lifeboat: "play.lbsg.net:19132",
    galaxite: "play.galaxite.net:19132",
    minehut: "bedrock.minehut.com:19132",
    geyser: "test.geysermc.org:19132",
  }),
);
const prismData = join(homedir(), ".var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher");
const accountDefault = join(
  prismData,
  `instances/StackAnvil Desktop ${javaTarget.minecraft}/minecraft/config/viafabricplus/bedrock.json`,
);
const children: ChildProcess[] = [];
let nativeClient: { pid: number; directory: string } | undefined;
let javaCleanup: OwnedProcesses | undefined;
let javaDisplayCleanup: OwnedProcesses | undefined;
let javaDataCleanup: (() => Promise<void>) | undefined;
const temporaryBuilds: string[] = [];
// SIGINT and SIGTERM abort this controller. Startup waits end at once; the scene loop checks it.
const stop = new AbortController();
let releaseCancellation: (() => void) | undefined;
const wait = (milliseconds: number) => pause(milliseconds, stop.signal);

function alive(pid?: number): boolean {
  if (!pid) return false;
  try {
    process.kill(pid, 0);
    return true;
  } catch {
    return false;
  }
}
async function logText(path: string): Promise<string> {
  return existsSync(path) ? readFile(path, "utf8") : "";
}
// Each replay starts with an empty Minecraft log directory. Log4j rotates latest.log at midnight.
export async function replayJavaLog(path: string): Promise<string> {
  const directory = dirname(path);
  if (!existsSync(directory)) return "";
  const archives = (await readdir(directory))
    .filter((name) => /^\d{4}-\d{2}-\d{2}-\d+\.log\.gz$/u.test(name))
    .toSorted((a, b) => a.localeCompare(b, "en", { numeric: true }));
  const parts: string[] = [];
  for (const archive of archives) {
    parts.push(gunzipSync(await readFile(join(directory, archive))).toString("utf8"));
  }
  parts.push(await logText(path));
  return parts.join("");
}

function service(
  program: string,
  args: string[],
  cwd: string,
  log: string,
  env = process.env,
): ChildProcess {
  const fd = openSync(log, "wx", 0o600);
  const child = spawn(program, args, { cwd, env, detached: true, stdio: ["ignore", fd, fd] });
  closeSync(fd);
  children.push(child);
  if (javaCleanup && child.pid) javaCleanup.capture(child.pid);
  return child;
}
const port = (purpose: string) => Effect.runPromise(tcpPortEffect(purpose));
async function ready(child: ChildProcess, file: string, pattern: RegExp): Promise<void> {
  const until = Date.now() + 60_000;
  while (Date.now() < until) {
    if (pattern.test(await logText(file))) return;
    if (!alive(child.pid)) throw new Error(`Service exited. Read ${file}.`);
    await wait(250);
  }
  throw new Error(`Service startup timed out. Read ${file}.`);
}

type SceneInterruption = "cancelled" | "client-ended" | "relay-ended";
interface SceneClock {
  now: () => number;
  sleep: (milliseconds: number) => Promise<void>;
}

const sceneClock: SceneClock = {
  now: () => performance.now(),
  sleep: (milliseconds) => Bun.sleep(milliseconds),
};

/**
 * A transfer can initialize gameplay on a later connection before the first connection delivers
 * movement, so accept any connection's marker alongside the session-level marker.
 */
function gameplayReady(directory: string): boolean {
  if (existsSync(join(directory, "gameplay-ready"))) return true;
  return readdirSync(directory).some(
    (name) =>
      /^connection-[1-9]\d*$/u.test(name) && existsSync(join(directory, name, "gameplay-ready")),
  );
}

export async function waitForGameplayScene(
  scene: {
    directory: string;
    setupMilliseconds: number;
    sceneMilliseconds: number;
    interrupted: () => Promise<SceneInterruption | undefined>;
    onReady: () => void;
    nativePacks?: { directory: string; onProgress: (files: number) => void };
  },
  clock = sceneClock,
): Promise<SceneInterruption | "not-ready" | "complete"> {
  let sceneReady = false;
  let until = clock.now() + scene.setupMilliseconds;
  let nextPackCheck = clock.now() + 10_000;
  let extracted = 0;
  for (;;) {
    const interruption = await scene.interrupted();
    if (interruption) return interruption;
    const now = clock.now();
    // A marker written during the final poll sleep still starts the scene window.
    if (!sceneReady && gameplayReady(scene.directory)) {
      sceneReady = true;
      until = now + scene.sceneMilliseconds;
      scene.onReady();
    }
    if (now >= until) return sceneReady ? "complete" : "not-ready";
    // Bedrock can spend minutes extracting files without sending another packet.
    if (!sceneReady && scene.nativePacks && now >= nextPackCheck) {
      nextPackCheck = now + 10_000;
      let files: number;
      try {
        const cache = new Bun.Glob("**/*");
        files = (
          await Array.fromAsync(cache.scan({ cwd: scene.nativePacks.directory, onlyFiles: true }))
        ).length;
      } catch {
        // The cache may not exist yet. Progress reporting must not interrupt a replay.
        files = 0;
      }
      if (files > extracted) {
        extracted = files;
        scene.nativePacks.onProgress(files);
      }
    }
    await clock.sleep(Num.clamp(until - clock.now(), { minimum: 0, maximum: 500 }));
  }
}

/**
 * Resolve the replay window for a captured-form fixture. The default covers a 60-second margin,
 * but never exceeds the replay limit; a timeline longer than that limit cannot be replayed.
 */
export function fixtureTimelineSeconds(
  fixturePlaybackSeconds: number | undefined,
  configuredSeconds: string | undefined,
  maxSeconds: number,
): number {
  const requiredSeconds = Math.ceil(fixturePlaybackSeconds ?? 0);
  if (requiredSeconds > maxSeconds)
    throw new Error(`The form fixture timeline exceeds the replay limit of ${maxSeconds} seconds.`);
  // ScenePlayback can pause for up to 45 seconds on a single pending subchunk request.
  const defaultSeconds =
    fixturePlaybackSeconds === undefined
      ? 120
      : Num.clamp(requiredSeconds + 60, { minimum: 120, maximum: maxSeconds });
  const seconds = Number(configuredSeconds ?? defaultSeconds);
  if (!Number.isInteger(seconds) || seconds < 20 || seconds > maxSeconds)
    throw new Error(`--seconds must be between 20 and ${maxSeconds}.`);
  if (seconds < requiredSeconds)
    throw new Error(
      `The form fixture requires at least ${requiredSeconds} seconds of playback. Increase --seconds to cover the timeline.`,
    );
  return seconds;
}

async function buildPlugin(
  jar: string,
): Promise<{ classes: string; plugin: string; build: string; observer: string }> {
  await mkdir(privateRoot, { recursive: true, mode: 0o700 });
  await chmod(privateRoot, 0o700);
  const build = await mkdtemp(join(privateRoot, "build-"));
  temporaryBuilds.push(build);
  const classes = join(build, "classes");
  await mkdir(classes, { recursive: true, mode: 0o700 });
  const source = join(root, "src/replay/java/net/pistonmaster/stackanvil/replay");
  const files = (await readdir(source))
    .filter((name) => name.endsWith(".java"))
    .map((name) => join(source, name));
  const library = join(
    root,
    "libs/bedrock-replay/src/main/java/net/pistonmaster/stackanvil/replay",
  );
  const core = (await readdir(library))
    .filter((name) => name.endsWith(".java"))
    .map((name) => join(library, name));
  await execute("javac", ["-cp", jar, "-d", classes, ...core, ...files]);
  await writeFile(
    join(classes, "viaproxy.yml"),
    "name: StackAnvilRecorder\nauthor: StackAnvil\nversion: 1\nmain: net.pistonmaster.stackanvil.replay.RecordingPlugin\n",
    { mode: 0o600 },
  );
  const plugin = join(build, "recorder.jar");
  await execute("jar", ["--create", "--file", plugin, "-C", classes, "."]);
  await writeFile(
    join(build, "log4j2.xml"),
    '<Configuration status="ERROR"><Appenders><Console name="console"><PatternLayout pattern="%level %logger: %msg%n"/></Console></Appenders><Loggers><Root level="warn"><AppenderRef ref="console"/></Root></Loggers></Configuration>\n',
    { mode: 0o600 },
  );
  const manifest = join(build, "controller-observer.mf");
  await writeFile(
    manifest,
    "Premain-Class: net.pistonmaster.stackanvil.replay.ControllerAuditAgent\n",
    {
      mode: 0o600,
    },
  );
  const observer = join(build, "controller-observer.jar");
  const observerClasses = (
    await readdir(join(classes, "net/pistonmaster/stackanvil/replay"))
  ).filter(
    (name) =>
      name === "ControllerAuditAgent.class" ||
      name.startsWith("ControllerAuditAgent$") ||
      name.startsWith("PrivateFiles"),
  );
  await execute("jar", [
    "--create",
    "--file",
    observer,
    "--manifest",
    manifest,
    ...observerClasses.flatMap((name) => [
      "-C",
      classes,
      `net/pistonmaster/stackanvil/replay/${name}`,
    ]),
  ]);
  return { classes, plugin, build, observer };
}
async function ui(args: string[], directory: string, client = "java"): Promise<void> {
  await execute(
    "bun",
    [
      join(root, "src/capture/cli.ts"),
      "ui",
      ...args,
      "--client",
      client,
      "--output-dir",
      directory,
    ],
    { cwd: root },
  );
  if (args[0] === "screenshot") await chmod(join(directory, `${args[1]}.png`), 0o600);
}
async function buildFabricRecorder(jar: string, build: string): Promise<string> {
  const libraries = join(prismData, "libraries/net/fabricmc/sponge-mixin");
  const versions = (await readdir(libraries)).toSorted().toReversed();
  const version = versions[0];
  if (!version) throw new Error("Prepare the Fabric integration instance first.");
  const mixin = join(libraries, version, `sponge-mixin-${version}.jar`);
  const classes = join(build, "fabric-classes");
  await mkdir(classes, { recursive: true, mode: 0o700 });
  const source = join(root, "src/replay/fabric/net/pistonmaster/stackanvil/replay/fabric");
  const files = [...new Bun.Glob("**/*.java").scanSync(source)].map((file) => join(source, file));
  await execute("javac", [
    "-proc:none",
    "-cp",
    `${jar}${delimiter}${mixin}`,
    "-d",
    classes,
    join(
      root,
      "libs/bedrock-replay/src/main/java/net/pistonmaster/stackanvil/replay/PrivateFiles.java",
    ),
    join(
      root,
      "libs/bedrock-replay/src/main/java/net/pistonmaster/stackanvil/replay/PacketJournal.java",
    ),
    join(root, "src/replay/java/net/pistonmaster/stackanvil/replay/CameraPresetAudit.java"),
    join(
      root,
      "libs/bedrock-replay/src/main/java/net/pistonmaster/stackanvil/replay/RecordingConnections.java",
    ),
    join(root, "src/replay/java/net/pistonmaster/stackanvil/replay/RecordingReadiness.java"),
    join(root, "src/replay/java/net/pistonmaster/stackanvil/replay/NetworkDelay.java"),
    ...files,
  ]);
  await writeFile(
    join(classes, "fabric.mod.json"),
    JSON.stringify({
      schemaVersion: 1,
      id: "stackanvil_recorder",
      version: "1.0.0",
      name: "StackAnvil private replay recorder",
      environment: "client",
      mixins: ["stackanvil-recorder.mixins.json"],
      depends: { "viafabricplus-bedrock": "*" },
    }),
    { mode: 0o600 },
  );
  await writeFile(
    join(classes, "stackanvil-recorder.mixins.json"),
    JSON.stringify({
      required: true,
      package: "net.pistonmaster.stackanvil.replay.fabric.mixin",
      compatibilityLevel: "JAVA_25",
      client: [
        "MixinPacketCodec",
        "MixinPlayerSkins",
        "MixinRenderStore",
        "MixinCustomEntity",
        "MixinCustomActorFrame",
        "MixinHeldItemLight",
        "MixinReplayCamera",
        "MixinPlayerFrame",
        "MixinMovementAudit",
        "MixinNativeSound",
        "MixinClientShutdown",
        "MixinJoinPackets",
      ],
    }),
    { mode: 0o600 },
  );
  const output = join(build, "fabric-recorder.jar");
  await execute("jar", ["--create", "--file", output, "-C", classes, "."]);
  return output;
}

async function launchJava(
  directory: string,
  address: string,
  client: "addon" | "proxy",
  recorder: string,
  graphics: GraphicsProfile,
  account?: string,
  guiScale?: number,
  softwareRendering = false,
  profile = false,
  packCache?: string,
): Promise<{ pid: number; log: string }> {
  const softwareIcd = "/usr/share/vulkan/icd.d/lvp_icd.x86_64.json";
  if (softwareRendering) {
    try {
      const { stdout } = await execute("flatpak", [
        "run",
        "--nodevice=all",
        "--command=cat",
        "org.prismlauncher.PrismLauncher",
        softwareIcd,
      ]);
      const manifest: unknown = JSON.parse(stdout);
      const library =
        isRecord(manifest) && isRecord(manifest["ICD"])
          ? manifest["ICD"]["library_path"]
          : undefined;
      if (typeof library !== "string" || !/(?:^|\/)libvulkan_lvp\.so(?:\.\d+)*$/u.test(library)) {
        throw new Error("Unexpected software Vulkan driver.");
      }
    } catch {
      throw new Error(
        "Software replay requires the readable lavapipe ICD in the Prism Flatpak runtime.",
      );
    }
  }
  const existingDisplay = await activeDisplay();
  const isolated = await displayEnv(true);
  if (!isolated) throw new Error("The replay lab requires a private virtual display.");
  if (javaCleanup && !existingDisplay) {
    const owned = await activeDisplay();
    if (!owned) throw new Error("The owned Java display disappeared.");
    javaDisplayCleanup = new OwnedProcesses();
    for (const pid of [
      owned.pid,
      ...(owned.inputPid ? [owned.inputPid] : []),
      ...(owned.audioPid ? [owned.audioPid] : []),
    ]) {
      javaDisplayCleanup.capture(pid);
      javaCleanup.exclude(pid);
    }
  }
  const sourceName = process.env["STACKANVIL_REPLAY_INSTANCE"] ?? integrationPrismNames.plain;
  const source = join(prismData, "instances", sourceName);
  if (!existsSync(join(source, "instance.cfg")))
    throw new Error("Prepare the integration Prism instance with bun run test:integration first.");
  await validateReplayProfile(source);
  const name = `Replay-${basename(directory)}`;
  const prism = join(directory, "prism");
  await mkdir(prism, { mode: 0o700 });
  await mkdir(join(prism, "logs"), { mode: 0o700 });
  await mkdir(join(prism, "instances"), { mode: 0o700 });
  javaDataCleanup = await prepareReplayPrismData(prismData, prism);
  const globalCfg = join(prism, "prismlauncher.cfg");
  if (existsSync(globalCfg)) await rebindReplayJavaConfig(globalCfg, prismData, prism);
  const instance = join(prism, "instances", name);
  await mkdir(instance, { mode: 0o700 });
  for (const file of ["instance.cfg", "mmc-pack.json"])
    await cp(join(source, file), join(instance, file));
  const cfgPath = join(instance, "instance.cfg");
  await rebindReplayJavaConfig(cfgPath, prismData, prism);
  if (profile) await enableReplayFlightRecording(cfgPath, join(directory, "client.jfr"));
  if (address.includes("://")) {
    // Prism's host/port launcher option appends a Java port to URI addresses.
    const pack = parseJson(
      Schema.Struct({
        components: Schema.Array(Schema.Struct({ uid: Schema.String, version: Schema.String })),
      }),
      await readFile(join(instance, "mmc-pack.json"), "utf8"),
    );
    const minecraft = pack.components.find((component) => component.uid === "net.minecraft");
    if (!minecraft) throw new Error("The integration instance has no Minecraft component.");
    const component = parseJson(
      Schema.Struct({ minecraftArguments: Schema.String }),
      await readFile(join(prismData, "meta/net.minecraft", `${minecraft.version}.json`), "utf8"),
    );
    const patched = {
      ...component,
      minecraftArguments: `${component.minecraftArguments} --quickPlayMultiplayer ${address}`,
    };
    await mkdir(join(instance, "patches"), { mode: 0o700 });
    await writeFile(join(instance, "patches/net.minecraft.json"), JSON.stringify(patched), {
      mode: 0o600,
    });
  }
  const game = join(instance, "minecraft");
  await mkdir(game, { mode: 0o700 });
  const releaseGame = await prepareReplayInstanceCleanup(prism, game);
  // Save the cache only after this run seeded it, so a failed launch cannot replace it.
  let keepPackCache: string | undefined;
  const releasePrism = javaDataCleanup;
  javaDataCleanup = async () => {
    if (keepPackCache) await keepReplayPackCache(game, keepPackCache);
    const results = await Promise.allSettled([releaseGame(), releasePrism()]);
    const errors = results
      .filter((result) => result.status === "rejected")
      .map((result): unknown => result.reason);
    if (errors.length > 0) throw new AggregateError(errors, "Replay dependency cleanup failed.");
  };
  for (const file of ["config", "options.txt"])
    if (existsSync(join(source, "minecraft", file)))
      await cp(join(source, "minecraft", file), join(game, file), {
        recursive: true,
        // Integration runs leave converted packs here; a replay must start from its own cache.
        filter: (path) => !isReplayPackCache(relative(join(source, "minecraft"), path)),
      });
  if (packCache) {
    await seedReplayPackCache(packCache, game);
    keepPackCache = packCache;
  }
  {
    // Every recording client gets these, including live recordings without --gui-scale.
    const optionsFile = join(game, "options.txt");
    const options = existsSync(optionsFile) ? await readFile(optionsFile, "utf8") : "";
    const replayOptions: [string, string][] = [
      ...(guiScale === undefined ? [] : [["guiScale", String(guiScale)] as [string, string]]),
      ["fullscreen", "false"],
      // Java's movement tutorial toast covers the top-right HUD that native comparisons inspect.
      ["tutorialStep", "none"],
      // The lab window starts unfocused; pausing on that would open the game menu on the first input.
      ["pauseOnLostFocus", "false"],
      // Match the native profile's gfx_field_of_view:60 (vertical, like Java's) instead of Java's 70.
      // Java stores (degrees - 70) / 40. At 70 the same scene drew 1.21 times smaller than native.
      ["fov", String((60 - 70) / 40)],
      // Profiling compares frame times, so neither the display refresh nor a cap may hide them.
      ...(profile
        ? ([
            ["overrideWidth", "1280"],
            ["overrideHeight", "720"],
            ["enableVsync", "false"],
            ["maxFps", "260"],
          ] as [string, string][])
        : []),
    ];
    await writeFile(optionsFile, withTestClientOptions(options, replayOptions), { mode: 0o600 });
  }
  const config = join(game, "config/viafabricplus");
  await mkdir(config, { recursive: true, mode: 0o700 });
  const settingsFile = join(config, "settings.json");
  const settings = existsSync(settingsFile)
    ? parseJson(JsonObjectSchema, await readFile(settingsFile, "utf8"))
    : {};
  await writeFile(
    settingsFile,
    JSON.stringify({
      ...settings,
      selected_protocol_version: client === "addon" ? "Bedrock 1.26.70" : javaTarget.minecraft,
      bedrock: replayBedrockSettings(settings["bedrock"], client),
    }),
    { mode: 0o600 },
  );
  await rm(join(config, "bedrock.json"), { force: true });
  if (account)
    await writeFile(join(config, "bedrock.json"), await readFile(account), { mode: 0o600 });
  if (client === "addon") {
    const assets = join(privateRoot, "client-assets");
    const existing = account ? join(dirname(account), "bedrock-assets") : undefined;
    if (!existsSync(assets) && existing && existsSync(existing))
      await cp(existing, assets, { recursive: true });
    await mkdir(assets, { recursive: true, mode: 0o700 });
    await chmod(assets, 0o700);
    await rm(join(config, "bedrock-assets"), { recursive: true, force: true });
    await symlink(assets, join(config, "bedrock-assets"), "dir");
  }
  // The fresh instance starts with an empty pack cache. Keep the default disk mode so the protocol and client sides
  // share converted UI layers within one join, as on a player's first join to a server.
  await writeFile(
    join(config, "viabedrock.yml"),
    "blob-cache: disabled\npack-cache: disk\ntranslate-resource-packs: true\n",
    { mode: 0o600 },
  );
  const mods = join(game, "mods");
  await mkdir(mods, { mode: 0o700 });
  const managed: string[] = [];
  for (const project of ["viafabricplus", "viafabricplus-bedrock"]) {
    const file = await artifact(project);
    await cp(file, join(mods, basename(file)));
    managed.push(basename(file));
  }
  managed.push("stackanvil-recorder.jar");
  await writeFile(join(instance, ".stackanvil-managed"), JSON.stringify({ files: managed }), {
    mode: 0o600,
  });
  if (graphics === "shaders") await installGraphicsProfile(instance);
  else if (graphics === "optimized") {
    await installModpack(instance);
    await configureShaders(instance);
  }
  await writeFile(
    join(directory, "graphics-profile.json"),
    `${JSON.stringify(
      { profile: graphics, ...(graphics === "shaders" ? { lock: await readGraphicsLock() } : {}) },
      null,
      2,
    )}\n`,
    { mode: 0o600 },
  );
  await cp(recorder, join(mods, "stackanvil-recorder.jar"));
  await installProfiler(game);
  await writeReplayArtifactEvidence(
    join(directory, "client-artifacts.json"),
    (await readdir(mods))
      .filter((file) => file.endsWith(".jar"))
      .toSorted()
      .map((file) => ({ role: "client-mod", path: join(mods, file) })),
  );
  await writeFile(join(game, "stackanvil-replay-directory.txt"), directory, { mode: 0o600 });
  const launcherLog = join(directory, "launcher.log");
  service(
    "flatpak",
    [
      "run",
      ...flatpakWaylandArguments(isolated),
      `--filesystem=${join(root, ".stackanvil/lab")}:ro`,
      `--filesystem=${directory}`,
      `--filesystem=${prismData}:ro`,
      ...(client === "addon" ? [`--filesystem=${join(privateRoot, "client-assets")}`] : []),
      ...(softwareRendering
        ? [
            "--nodevice=all",
            "--env=LIBGL_ALWAYS_SOFTWARE=1",
            "--env=GALLIUM_DRIVER=llvmpipe",
            "--env=MESA_LOADER_DRIVER_OVERRIDE=llvmpipe",
            `--env=VK_DRIVER_FILES=${softwareIcd}`,
          ]
        : []),
      "org.prismlauncher.PrismLauncher",
      "--dir",
      prism,
      "--launch",
      name,
      ...(address.includes("://") ? [] : ["--server", address]),
    ],
    root,
    launcherLog,
    isolated,
  );
  const until = Date.now() + 60_000;
  while (Date.now() < until) {
    const { stdout } = await execute("ps", ["-eo", "pid=,args="], { maxBuffer: 8 * 1024 * 1024 });
    const pid = findPrismProcess(stdout, name);
    javaCleanup?.captureDescendants();
    if (pid !== undefined) {
      if (basename(await readlink(`/proc/${pid}/exe`)) !== "java" || !javaCleanup?.owns(pid)) {
        throw new Error("Matching Java process is not a captured private launcher descendant.");
      }
      return { pid, log: join(game, "logs/latest.log") };
    }
    await wait(500);
  }
  throw new Error(`Minecraft startup timed out. Read ${launcherLog}.`);
}
async function launchNative(
  directory: string,
  bind: number,
  nativeHome?: string,
  manualConnect = false,
  offline?: NativeOfflineProof,
): Promise<{ pid: number; log: string; packDirectory: string }> {
  const isolated = await displayEnv(true);
  if (!isolated) throw new Error("Native recording requires the lab's private display.");
  const source = resolve(
    nativeHome ??
      process.env["STACKANVIL_REPLAY_BEDROCK_HOME"] ??
      join(homedir(), ".local/share/bedrock-on-linux"),
  );
  const runtime = join(privateRoot, "native-client");
  await prepareNativeProfile({ source, privateRoot, runtime });
  if (!offline) await removeNativeRecordingServers(join(runtime, "compatdata/pfx"));
  const replayPrefix = offline
    ? await prepareNativeReplayPrefix({
        privateRoot,
        directory,
        sourcePrefix: process.env["BOL_WINEPREFIX"] || join(runtime, "compatdata/pfx"),
        port: bind,
      })
    : undefined;
  const temporary = join(
    replayPrefix ?? join(runtime, "compatdata/pfx"),
    "drive_c/users/steamuser/AppData/Local/Temp/Minecraft Bedrock/minecraftpe",
  );
  const packDirectory = join(temporary, "packcache/resource");
  for (const cache of [packDirectory, join(temporary, "ResPackDownloads")]) {
    if (!existsSync(cache)) continue;
    if (!(await realpath(cache)).startsWith(`${await realpath(replayPrefix ?? runtime)}/`))
      throw new Error("The native server pack cache escapes the private profile.");
    for (const entry of await readdir(cache))
      await rm(join(cache, entry), { recursive: true, force: true });
  }
  const app = join(root, ".stackanvil/tools/bedrock-on-linux/squashfs-root");
  const python = join(app, "usr/python/bin/python3.12");
  if (!existsSync(python))
    throw new Error("Prepare BedrockOnLinux with bun run capture prepare-launcher first.");
  const log = join(directory, "native-client.log");
  const nativeEnv = {
    ...isolated,
    BOL_HOME: runtime,
    APPDIR: app,
    ...(replayPrefix ? { BOL_WINEPREFIX: replayPrefix } : {}),
  };
  const { child } = await launchUnderLease(
    nativeClientResource(nativeEnv),
    `native replay in ${directory}`,
    () => {
      const started = service(
        python,
        [join(root, "scripts/bedrock-wayland.py"), join(app, "usr/bin/bedrock-on-linux"), "play"],
        root,
        log,
        nativeEnv,
      );
      if (!started.pid) throw new Error("The native client did not start.");
      return { child: started, pid: started.pid };
    },
  );
  if (!child.pid) throw new Error("The native client did not start.");
  nativeClient = { pid: child.pid, directory };
  const until = Date.now() + 90_000;
  while (Date.now() < until) {
    if (!alive(child.pid)) throw new Error(`Native client exited. Read ${log}.`);
    const state = await execute(
      "bun",
      [join(root, "src/capture/cli.ts"), "ui", "list", "--client", "bedrock"],
      { cwd: root },
    );
    if (state.stdout.includes('"title": "Minecraft"')) break;
    await wait(1000);
  }
  await wait(20_000);
  await ui(["screenshot", "native-menu"], directory, "bedrock");
  if (offline)
    await requireNativeReplayProcessNamespaces(offline, [
      process.pid,
      ...children.flatMap((owned) => (owned.pid ? [owned.pid] : [])),
    ]);
  if (manualConnect) {
    print(`Native client is waiting for verified manual connection to 127.0.0.1:${bind}.`);
    return { pid: child.pid, log, packDirectory };
  }
  const trusted = await joinNativeServer(
    {
      ui: async (args) => {
        const result = await execute(
          "bun",
          [
            join(root, "src/capture/cli.ts"),
            "ui",
            ...args,
            "--client",
            "bedrock",
            "--output-dir",
            directory,
          ],
          { cwd: root },
        );
        if (args[0] === "screenshot") await chmod(join(directory, `${args[1]}.png`), 0o600);
        return result.stdout;
      },
      wait,
    },
    { name: nativeRecordingServerName, address: "127.0.0.1", port: bind },
  );
  if (!trusted) print("The native client did not ask to trust the loopback server.");
  return { pid: child.pid, log, packDirectory };
}

async function stopAll(directory: string, gamePid?: number): Promise<void> {
  if (javaCleanup) {
    const processes = javaCleanup;
    await stopReplayJavaProcesses(processes, gamePid, undefined, () =>
      requestReplayJavaStop(directory, () => {
        if (gamePid !== undefined) processes.signal(gamePid, "SIGTERM");
      }),
    );
    return;
  }
  if (nativeClient && alive(nativeClient.pid)) {
    try {
      await ui(["key", "Alt+F4"], nativeClient.directory, "bedrock");
      const until = Date.now() + 30_000;
      while (Date.now() < until && alive(nativeClient.pid)) await Bun.sleep(250);
    } catch {
      printError(
        "The private Bedrock window could not close normally. Read the native client log before launching it again.",
      );
    }
  }
  if (nativeClient) {
    // Pack export may still be finishing after the native client closes its connection.
    const until = Date.now() + 40_000;
    const proxyLog = join(nativeClient.directory, "proxy.log");
    while (Date.now() < until && children.some((child) => alive(child.pid))) {
      if (
        /StackAnvil native capture connection closed|Native connection failed:|Native capture failed:/u.test(
          await logText(proxyLog),
        )
      )
        break;
      await Bun.sleep(250);
    }
  }
  if (gamePid !== undefined && alive(gamePid)) process.kill(gamePid, "SIGTERM");
  for (const child of children.toReversed())
    if (child.pid !== undefined && alive(child.pid)) process.kill(-child.pid, "SIGTERM");
  // Native channel cleanup can wait up to 35 seconds for pending pack downloads.
  const until = Date.now() + (nativeClient ? 45_000 : 10_000);
  while (Date.now() < until && (alive(gamePid) || children.some((child) => alive(child.pid))))
    await Bun.sleep(100);
  if (gamePid !== undefined && alive(gamePid)) process.kill(gamePid, "SIGKILL");
  for (const child of children.toReversed())
    if (child.pid !== undefined && alive(child.pid)) process.kill(-child.pid, "SIGKILL");
}
async function main(): Promise<void> {
  const [mode, input, ...args] = Bun.argv.slice(2);
  if (mode === "--help" || mode === "help" || (mode === "form-fixture" && input === "--help")) {
    print(`Usage: bun run server-replay <record server|replay directory|inspect directory> [--seconds 120]
       bun run server-replay record public --target host:port [--client addon|native] [--allow-transfers] [--latency-ms N] [--loss-percent N]
       bun run server-replay form-fixture /absolute/plan.json [--dry-run] [--verbose]
       bun run server-replay form-fixture /absolute/plan.json --apply --reviewed-preview <sha256> [--verbose]

Form fixtures combine a protocol-2193 bootstrap, captured form JSON, and declared decrypted packs.
The default is a read-only verbose preview. Apply creates a fresh private directory only.
Fixture replay defaults to at least the journal timeline plus 60 seconds for request waits.
An explicit fixture replay timeout must cover the journal timeline and is capped at 1200 seconds.
Java replay options: --gui-scale 1..4 --software-rendering --profile. Virtual display and zero audio remain enabled.
--profile records client.jfr at 1280x720 with vsync off and maxFps set to 260.
--in-band-packs sends replay archives through game packets instead of loopback HTTP.
--pack-cache DIR seeds the add-on's disk pack cache from DIR and saves it back after the run, to measure a rejoin.
Live add-on and native recordings accept --allow-transfers to save each connection separately.
Live native recordings accept --native-ice-address <local-ip> for a specific host interface.
Live add-on and native recordings accept --latency-ms 1..1000 to delay each direction and
--loss-percent 1..50 to deliver that share of packets one retransmission late, in order.`);
    return;
  }
  if (mode === "selftest") {
    releaseCancellation = trapCancellation(stop);
    const jar = await artifact("viaproxy");
    const { classes } = await buildPlugin(jar);
    for (const test of [
      "ReplaySelfTest",
      "NativeCaptureSelfTest",
      "NativeShutdownSelfTest",
      "NetworkDelaySelfTest",
      "PrivateFilesSelfTest",
      "RecordingConnectionsSelfTest",
      "RecordingReadinessSelfTest",
    ]) {
      const { stdout } = await execute("java", [
        "-cp",
        `${classes}${delimiter}${jar}`,
        `net.pistonmaster.stackanvil.replay.${test}`,
      ]);
      print(stdout.trim());
    }
    return;
  }
  if (mode === "form-fixture" && input) {
    if (args.includes("--apply") && args.includes("--dry-run"))
      throw new Error("Choose --dry-run or --apply.");
    const known = new Set(["--apply", "--dry-run", "--verbose", "--reviewed-preview"]);
    for (let index = 0; index < args.length; index++) {
      if (!known.has(args[index] ?? "")) throw new Error("Unknown form fixture option.");
      if (args[index] === "--reviewed-preview") index++;
    }
    const reviewedAt = args.indexOf("--reviewed-preview");
    const reviewed = reviewedAt === -1 ? undefined : args[reviewedAt + 1];
    if (args.includes("--apply") && (!reviewed || !/^[0-9a-f]{64}$/u.test(reviewed))) {
      throw new Error("Fixture creation requires --apply --reviewed-preview <preview-sha256>.");
    }
    if (!args.includes("--apply") && reviewed !== undefined)
      throw new Error("--reviewed-preview requires --apply.");
    const preview = await Effect.runPromise(
      prepareFormFixture(
        resolve(input),
        privateRoot,
        args.includes("--apply") ? reviewed : undefined,
      ),
    );
    print(JSON.stringify(preview, null, 2));
    return;
  }
  if (mode === "inspect" && input) {
    print(JSON.stringify(await inspectJournal(join(resolve(input), "packets.sbr")), null, 2));
    return;
  }
  if (!input || (mode !== "record" && mode !== "replay"))
    throw new Error(
      "Run bun run server-replay --help for recording, replay, and form-fixture usage.",
    );
  requireSessionOptions(args);
  const inBandPacks = args.includes("--in-band-packs");
  if (inBandPacks && mode !== "replay")
    throw new Error("--in-band-packs requires a replay session.");
  const option = (name: string) => {
    const at = args.indexOf(name);
    return at === -1 ? undefined : args[at + 1];
  };
  const configuredSeconds = option("--seconds");
  const client = option("--client") ?? (mode === "replay" ? "addon" : "proxy");
  const nativeIceAddress = option("--native-ice-address");
  if (
    args.includes("--native-ice-address") &&
    (mode !== "record" || client !== "native" || !nativeIceAddress || !isIP(nativeIceAddress))
  )
    throw new Error(
      "--native-ice-address requires a live native recording and a local IP address.",
    );
  const packCache =
    option("--pack-cache") === undefined ? undefined : resolve(option("--pack-cache") ?? "");
  if (
    args.includes("--pack-cache") &&
    (mode !== "replay" || client !== "addon" || packCache === undefined)
  )
    throw new Error("--pack-cache requires an add-on replay and a directory.");
  const transportOnly = args.includes("--transport-only");
  const guiScale = option("--gui-scale") === undefined ? undefined : Number(option("--gui-scale"));
  const softwareRendering = args.includes("--software-rendering");
  const allowTransfers = args.includes("--allow-transfers");
  const latency = option("--latency-ms") === undefined ? 0 : Number(option("--latency-ms"));
  if (
    args.includes("--latency-ms") &&
    (mode !== "record" ||
      client === "proxy" ||
      !Number.isInteger(latency) ||
      latency < 1 ||
      latency > 1000)
  )
    throw new Error("--latency-ms requires a live add-on or native recording and 1 to 1000 ms.");
  const loss = option("--loss-percent") === undefined ? 0 : Number(option("--loss-percent"));
  if (
    args.includes("--loss-percent") &&
    (mode !== "record" || client === "proxy" || !Number.isInteger(loss) || loss < 1 || loss > 50)
  )
    throw new Error("--loss-percent requires a live add-on or native recording and 1 to 50.");
  if (allowTransfers && (mode !== "record" || client === "java"))
    throw new Error("--allow-transfers requires a live add-on or native recording.");
  if (guiScale !== undefined && (!Number.isInteger(guiScale) || guiScale < 1 || guiScale > 4))
    throw new Error("--gui-scale must be between 1 and 4.");
  if (
    client === "native" &&
    (guiScale !== undefined || softwareRendering || args.includes("--profile"))
  )
    throw new Error("Java GUI/rendering options cannot change the native client guard.");
  const graphics = args.includes("--shaders")
    ? "shaders"
    : args.includes("--modpack")
      ? "optimized"
      : "plain";
  if (client === "native" && graphics !== "plain")
    throw new Error("--modpack and --shaders require a Java client.");
  if (client !== "addon" && client !== "proxy" && client !== "native")
    throw new Error("--client must be addon, proxy, or native.");
  const recording = mode === "replay" ? resolve(input) : undefined;
  const fixturePlaybackSeconds =
    recording !== undefined && existsSync(join(recording, "fixture.json"))
      ? await readFormFixturePlaybackSeconds(recording)
      : undefined;
  const maxSeconds = mode === "record" ? 3600 : fixturePlaybackSeconds === undefined ? 300 : 1200;
  const seconds = fixtureTimelineSeconds(fixturePlaybackSeconds, configuredSeconds, maxSeconds);
  if (client !== "native") javaCleanup = new OwnedProcesses();
  const nativeOffline =
    mode === "replay" && client === "native" ? await requireNativeOfflineReplay() : undefined;
  let target = servers.get(input);
  if (mode === "record" && input !== "local" && input !== "public" && option("--target"))
    throw new Error(
      "--target requires record local or public. Named servers use their configured address.",
    );
  if (mode === "record" && input === "local") {
    target = option("--target");
    if (!/^(?:nethernet:\/\/)?127\.0\.0\.1:\d+$/u.test(target ?? ""))
      throw new Error(
        "Local recordings require --target 127.0.0.1:port or nethernet://127.0.0.1:port.",
      );
  } else if (mode === "record" && input === "public") {
    target = publicTarget(option("--target"));
  } else if (mode === "record" && !target) throw new Error("Unknown server.");
  if (client === "native" && target?.startsWith("nethernet-xbox-json-rpc://"))
    throw new Error("Xbox JSON-RPC recordings require --client addon or --client proxy.");
  const hive = mode === "record" && target !== undefined && hiveTarget(target);
  if (hive && client !== "native" && !args.includes("--allow-hive"))
    throw new Error(
      "The Hive's anti-cheat can ban translated clients. Use an official client capture, or explicitly pass --allow-hive for this diagnostic join.",
    );
  releaseCancellation = trapCancellation(stop);
  const jar = await artifact("viaproxy");
  await mkdir(privateRoot, { recursive: true, mode: 0o700 });
  await chmod(privateRoot, 0o700);
  const { classes, plugin, build, observer } = await buildPlugin(jar);
  const recorder = client !== "native" ? await buildFabricRecorder(jar, build) : "";
  const directory = join(
    privateRoot,
    `${new Date().toISOString().replaceAll(":", "-")}-${mode}-${mode === "record" ? input : "scene"}`,
  );
  await mkdir(directory, { mode: 0o700 });
  if (allowTransfers)
    await writeFile(join(directory, "allow-transfers"), "1\n", { mode: 0o600, flag: "wx" });
  // The add-on recorder delays each direction by this many milliseconds.
  if (latency > 0)
    await writeFile(join(directory, "latency-ms"), `${latency}\n`, { mode: 0o600, flag: "wx" });
  if (loss > 0)
    await writeFile(join(directory, "loss-percent"), `${loss}\n`, { mode: 0o600, flag: "wx" });
  const proxyHome = join(directory, "proxy");
  await mkdir(proxyHome, { mode: 0o700 });
  await writeFile(
    join(proxyHome, "viabedrock.yml"),
    "blob-cache: disabled\npack-cache: disabled\ntranslate-resource-packs: true\n",
    { mode: 0o600 },
  );
  await mkdir(join(proxyHome, "plugins"), { mode: 0o700 });
  await writeFile(join(proxyHome, "plugins/recorder.jar"), await readFile(plugin), { mode: 0o600 });
  await writeReplayArtifactEvidence(join(directory, "transport-artifacts.json"), [
    { role: "transport", path: jar },
    { role: "proxy-recorder", path: join(proxyHome, "plugins/recorder.jar") },
  ]);
  if (mode === "record" && client === "proxy" && (input !== "local" || option("--account"))) {
    const authPath = resolve(
      option("--account") ?? process.env["STACKANVIL_BEDROCK_ACCOUNT"] ?? accountDefault,
    );
    const auth = {
      ...parseJson(JsonObjectSchema, await readFile(authPath, "utf8")),
      accountType: "net.raphimc.viaproxy.saves.impl.accounts.BedrockAccount",
    };
    await writeFile(join(proxyHome, "saves.json"), JSON.stringify({ accountsV4: [auth] }), {
      mode: 0o600,
    });
  }
  const ownedDisplay = !(await activeDisplay());
  let gamePid: number | undefined;
  let unexpectedClientExit = false;
  let sceneResult: Awaited<ReturnType<typeof waitForGameplayScene>>;
  stop.signal.throwIfAborted();
  try {
    let replayServer: ChildProcess | undefined;
    if (recording !== undefined) {
      if (fixturePlaybackSeconds === undefined)
        await inspectJournal(join(recording, "packets.sbr"));
      if (client !== "native") {
        const { stdout } = await execute("java", [
          `-Dlog4j2.configurationFile=${join(build, "log4j2.xml")}`,
          "-cp",
          `${classes}${delimiter}${jar}`,
          "net.pistonmaster.stackanvil.replay.SceneFeatures",
          join(recording, "packets.sbr"),
        ]);
        const features = parseJson(SceneFeaturesSchema, stdout);
        if (features.localGeometrySkinUpdates && client === "proxy")
          await writeFile(join(directory, "replay-local-avatar.txt"), "1\n", { mode: 0o600 });
        if (features.localGeometrySkinUpdates && client === "addon")
          await execute("java", [
            `-Dlog4j2.configurationFile=${join(build, "log4j2.xml")}`,
            "-cp",
            `${classes}${delimiter}${jar}`,
            "net.pistonmaster.stackanvil.replay.SceneFeatures",
            "--self-identity",
            join(recording, "packets.sbr"),
            join(directory, "replay-self-uuid.txt"),
          ]);
      }
      // Every replay client reaches ReplayServer through TCP HTTP NetherNet signaling.
      const replayPort = await port("replay relay");
      const log = join(directory, "replay.log");
      replayServer = service(
        "java",
        [
          `-Dlog4j2.configurationFile=${join(build, "log4j2.xml")}`,
          "-cp",
          `${classes}${delimiter}${jar}`,
          "net.pistonmaster.stackanvil.replay.ReplayServer",
          recording,
          String(replayPort),
          ...(inBandPacks ? ["--in-band-packs"] : []),
        ],
        directory,
        log,
      );
      await ready(replayServer, log, /StackAnvil replay ready/u);
      target = `nethernet://127.0.0.1:${replayPort}`;
    }
    if (target === undefined) throw new Error("Unknown server.");
    const bind = client === "addon" ? undefined : await port("replay ViaProxy");
    const proxyLog = join(directory, "proxy.log");
    let child: ChildProcess | undefined;
    if (client === "proxy") {
      child = service(
        "java",
        [
          ...(mode === "replay"
            ? [`-javaagent:${observer}=${join(directory, "controller-audit.json")}`]
            : []),
          "-DskipUpdateCheck",
          `-Dstackanvil.recording=${directory}`,
          "-jar",
          jar,
          "cli",
          "--bind-address",
          `127.0.0.1:${bind}`,
          "--target-address",
          viaProxyTarget(target),
          "--target-version",
          "Bedrock 1.26.70",
          "--auth-method",
          mode === "record" && (input !== "local" || option("--account")) ? "ACCOUNT" : "NONE",
          "--minecraft-account-index",
          "0",
          "--log-ips",
          "false",
        ],
        proxyHome,
        proxyLog,
      );
      await ready(child, proxyLog, /ViaProxy started successfully/u);
    } else if (client === "native") {
      const destination = viaProxyTarget(target);
      const separator = destination.lastIndexOf(":");
      const account =
        mode === "replay" || (input === "local" && !option("--account"))
          ? "offline"
          : resolve(
              option("--account") ?? process.env["STACKANVIL_BEDROCK_ACCOUNT"] ?? accountDefault,
            );
      const iceAddress = nativeOffline?.iceAddress ?? nativeIceAddress;
      child = service(
        "java",
        [
          `-Dlog4j2.configurationFile=${join(build, "log4j2.xml")}`,
          "-cp",
          `${classes}${delimiter}${jar}`,
          "net.pistonmaster.stackanvil.replay.NativeCaptureProxy",
          directory,
          String(bind),
          destination.slice(0, separator),
          destination.slice(separator + 1),
          account,
          ...(iceAddress ? ["--ice-address", iceAddress] : []),
          ...(allowTransfers ? ["--allow-transfers"] : []),
          ...(latency > 0 ? ["--latency-ms", String(latency)] : []),
          ...(loss > 0 ? ["--loss-percent", String(loss)] : []),
        ],
        directory,
        proxyLog,
      );
      await ready(child, proxyLog, /StackAnvil native capture ready/u);
    }
    const assetAccount =
      client === "addon"
        ? (option("--account") ??
          (mode === "record" && input !== "local"
            ? (process.env["STACKANVIL_BEDROCK_ACCOUNT"] ?? accountDefault)
            : undefined))
        : undefined;
    const game: { pid: number; log: string; packDirectory?: string } =
      client === "native"
        ? await launchNative(
            directory,
            required(bind, "The native client port"),
            option("--native-home"),
            mode === "replay" || args.includes("--native-manual-connect"),
            nativeOffline,
          )
        : await launchJava(
            directory,
            client === "addon" ? target : `127.0.0.1:${bind}`,
            client,
            recorder,
            graphics,
            assetAccount ? resolve(assetAccount) : undefined,
            guiScale,
            softwareRendering,
            args.includes("--profile"),
            packCache,
          );
    gamePid = game.pid;
    print(`Private ${mode} session: ${directory}`);
    // The Java client locks a Wayland pointer only while it is over its window. Placing it there before the world
    // grabs the mouse lets later `ui look` motions turn the camera instead of moving a free cursor elsewhere.
    let javaPointerPlaced = client === "native";
    sceneResult = await waitForGameplayScene({
      directory,
      ...(game.packDirectory && {
        nativePacks: {
          directory: game.packDirectory,
          onProgress: (files: number) => {
            print(`Bedrock has extracted ${files} resource pack files. Waiting for gameplay.`);
          },
        },
      }),
      setupMilliseconds: client === "native" ? 300_000 : 1_200_000,
      sceneMilliseconds: seconds * 1000,
      onReady: () => {
        print(
          `${client === "native" ? "Native" : "Java"} gameplay observed; capturing the full ${seconds}-second scene.`,
        );
      },
      interrupted: async () => {
        if (stop.signal.aborted) return "cancelled";
        if ((child && !alive(child.pid)) || (replayServer && !alive(replayServer.pid)))
          return "relay-ended";
        if (client === "native" && nativeSessionEnded(await logText(proxyLog), allowTransfers))
          return "relay-ended";
        if (!alive(gamePid) || clientSessionFailed(await logText(game.log), allowTransfers))
          return "client-ended";
        javaCleanup?.captureDescendants();
        if (!javaPointerPlaced) {
          try {
            await ui(["move", "0.5", "0.5"], directory, "java");
            javaPointerPlaced = true;
          } catch {
            // The Java window has not appeared yet.
          }
        }
        return undefined;
      },
    });
    const clientLog = client === "native" ? await logText(game.log) : await replayJavaLog(game.log);
    await writeFile(join(directory, "client.log"), clientLog, { mode: 0o600 });
    try {
      await ui(["screenshot", "scene"], directory, client === "native" ? "bedrock" : "java");
    } catch {
      await writeFile(
        join(directory, "screenshot-error.txt"),
        "The private client window was unavailable for a screenshot. Read client.log.\n",
        { mode: 0o600 },
      );
    }
    unexpectedClientExit = !alive(gamePid);
  } finally {
    try {
      await cleanupReplaySession({
        recordOwnership: async () => {
          if (javaCleanup)
            await writeFile(
              join(directory, "process-ownership.json"),
              JSON.stringify(
                {
                  java: javaCleanup.all(),
                  display: javaDisplayCleanup?.all() ?? [],
                },
                null,
                2,
              ),
              { mode: 0o600 },
            );
        },
        stopProcesses: () => stopAll(directory, gamePid),
        releaseDependencies: async () => {
          if (javaDataCleanup) {
            await javaDataCleanup();
            javaDataCleanup = undefined;
          }
        },
        stopDisplay: async () => {
          const displayProcesses = javaDisplayCleanup;
          if (ownedDisplay)
            await stopDisplay(
              displayProcesses
                ? {
                    process: (pid) => {
                      if (!displayProcesses.alive(pid))
                        throw new Error("Owned display process exited before teardown.");
                    },
                    audioModule: async (id) => {
                      const { stdout } = await execute("pactl", ["list", "modules", "short"]);
                      requireOwnedSilentModule(stdout, id, silentModuleArgs.join(" "));
                    },
                  }
                : undefined,
            );
        },
      });
    } finally {
      // Proxy libraries write their own saves with default permissions.
      for (const name of ["saves.json", "viaproxy.yml"])
        if (existsSync(join(proxyHome, name))) await chmod(join(proxyHome, name), 0o600);
    }
  }
  if (client === "native") {
    // The relay reports the failed check, such as an account mismatch, without credentials.
    const failure = /(?:Native connection failed|Native capture failed): ([^\n]*)/u.exec(
      await logText(join(directory, "proxy.log")),
    );
    if (failure)
      throw new Error(
        `The native recorder failed: ${failure[1]}. This capture is incomplete; read its private proxy log.`,
      );
  }
  if (sceneResult === "relay-ended")
    throw new Error(
      "The relay exited or closed the connection before the scene deadline. Read the private relay logs and any partial journal.",
    );
  if (sceneResult === "not-ready")
    throw new Error(
      `The ${client === "native" ? "native" : "Java"} client never reached initialized gameplay. Read the private logs and screenshot.`,
    );
  if (
    client === "native" &&
    /Native pack observation failed:/u.test(await logText(join(directory, "proxy.log")))
  )
    throw new Error(
      "Native pack reconstruction failed. The raw recording is preserved for offline repair; read its private proxy log.",
    );
  if (
    client === "native" &&
    !/StackAnvil native pack observation complete/u.test(
      await logText(join(directory, "proxy.log")),
    )
  )
    throw new Error(
      "Native pack reconstruction did not finish before shutdown. The raw recording is preserved; read its private proxy log.",
    );
  if (unexpectedClientExit || sceneResult === "cancelled" || stop.signal.aborted)
    throw new Error(
      "The client exited or the run was cancelled before normal cleanup. Read its private client log.",
    );
  if (clientSessionFailed(await logText(join(directory, "client.log")), allowTransfers)) {
    throw new Error(
      "The client disconnected or failed during the captured session. Read its private client log.",
    );
  }
  if (mode === "record" && graphics === "shaders") {
    const failures = graphicsFailures(
      await logText(join(directory, "client.log")),
      (await readGraphicsLock()).shader.filename,
    );
    if (failures.length > 0) throw new Error(`${failures.join(" ")} Read the private client log.`);
  }
  if (!existsSync(join(directory, "packets.sbr")))
    throw new Error(
      "The client produced no packet journal. Read its private client and server logs.",
    );
  const summary = await inspectJournal(join(directory, "packets.sbr"));
  const connections = [];
  if (allowTransfers) {
    const names = (await readdir(directory))
      .filter((name) => /^connection-[1-9]\d*$/u.test(name) && Number(name.slice(11)) >= 2)
      .toSorted((left, right) => Number(left.slice(11)) - Number(right.slice(11)));
    for (const name of names) {
      const connection = await inspectJournal(join(directory, name, "packets.sbr"));
      if (!connection.reachedStartGame || !connection.reachedSpawn || !connection.reachedGameplay)
        throw new Error(
          `Transfer ${name} did not reach initialized gameplay. Read its private journal.`,
        );
      connections.push({ directory: name, summary: connection });
    }
  }
  await writeFile(
    join(directory, "manifest.json"),
    `${JSON.stringify({ schema: 1, mode, client, graphics, server: mode === "record" ? input : undefined, target: mode === "record" ? target : undefined, capturedAt: new Date().toISOString(), summary, ...(allowTransfers ? { connections } : {}) }, null, 2)}\n`,
    { mode: 0o600 },
  );
  print(JSON.stringify(summary, null, 2));
  print(`Saved private ${mode} artifacts: ${directory}`);
  if (!summary.reachedStartGame || !summary.reachedSpawn)
    throw new Error(
      "The server did not announce initialization and spawn. Read its private logs and screenshot.",
    );
  if (!summary.reachedGameplay)
    throw new Error(
      "The server announced spawn, but the client did not initialize its player and begin gameplay movement. Read its private logs and screenshot.",
    );
  if (
    mode === "replay" &&
    !/StackAnvil replay scene complete/u.test(await logText(join(directory, "replay.log")))
  )
    throw new Error("The replay stopped before the complete scene was sent.");
  if (mode === "replay") {
    const original = await inspectJournal(join(resolve(input), "packets.sbr"));
    if (original.sceneSha256 !== summary.sceneSha256)
      throw new Error("The replay changed or omitted scene packet payloads.");
    if (client === "native") {
      if (!summary.serverboundIds[113] || !summary.serverboundIds[144])
        throw new Error(
          "The official client did not acknowledge its local player and begin gameplay input.",
        );
      if (
        !existsSync(join(directory, "scene.png")) ||
        existsSync(join(directory, "screenshot-error.txt"))
      )
        throw new Error("The official replay produced no reference screenshot.");
      await writeFile(
        join(directory, "verification.json"),
        JSON.stringify(
          {
            transport: "pass",
            rendering: "reference-captured",
            evidence: [
              "complete unchanged scene payloads",
              "native local-player initialization",
              "native gameplay input",
              "resource-pack reconstruction",
              "reference screenshot",
            ],
          },
          null,
          2,
        ),
        { mode: 0o600 },
      );
      print(
        "PASS offline official-client transport: complete unchanged scene, native gameplay acknowledgments, and saved reference screenshot.",
      );
      return;
    }
    const clientLog = await logText(join(directory, "client.log"));
    if (!/Reloading ResourceManager:.*server\//u.test(clientLog))
      throw new Error("Java did not load the replay resource pack.");
    const { stdout } = await execute("java", [
      `-Dlog4j2.configurationFile=${join(build, "log4j2.xml")}`,
      "-cp",
      `${classes}${delimiter}${jar}`,
      "net.pistonmaster.stackanvil.replay.SceneFeatures",
      join(resolve(input), "packets.sbr"),
    ]);
    const expected = parseJson(SceneFeaturesSchema, stdout);
    const auditFile = join(directory, "render-audit.json");
    const savedAudit: unknown = existsSync(auditFile)
      ? JSON.parse(await readFile(auditFile, "utf8"))
      : undefined;
    const audit = isRenderAudit(savedAudit) ? savedAudit : undefined;
    const controllerFile = join(directory, "controller-audit.json");
    const savedControllerAudit: unknown =
      client === "proxy" && existsSync(controllerFile)
        ? JSON.parse(await readFile(controllerFile, "utf8"))
        : undefined;
    const controllerAudit = isControllerAudit(savedControllerAudit)
      ? savedControllerAudit
      : undefined;
    const evaluationLog =
      client === "proxy"
        ? `${clientLog}\n${await logText(join(directory, "proxy.log"))}`
        : clientLog;
    const failures = [
      ...verifyRendering(expected, audit, evaluationLog, !!original.ids[12], {
        required: client === "proxy",
        audit: controllerAudit,
      }),
      ...graphicsFailures(
        clientLog,
        graphics === "shaders" ? (await readGraphicsLock()).shader.filename : undefined,
      ),
    ];
    await writeFile(
      join(directory, "verification.json"),
      JSON.stringify(
        {
          transport: "pass",
          rendering: failures.length > 0 ? "fail" : "pass",
          failures,
          unregisteredActors: expected.unregisteredActorIdentifiers ?? [],
          expected,
          controllerAudit,
        },
        null,
        2,
      ),
      { mode: 0o600 },
    );
    print(
      "PASS offline scene transport: playable spawn, complete payloads, and Java resource pack load.",
    );
    if (failures.length > 0) {
      print(`Rendering checks: ${failures.join(" ")}`);
      if (!transportOnly)
        throw new Error(
          "Rendering verification failed. Read the private verification report and client log.",
        );
    } else
      print(
        "PASS native rendering checks: recorded skins installed unchanged, native renderers selected, and no unresolved model or block errors.",
      );
  }
}

async function removeTemporaryBuilds() {
  // A failed stop must keep dependencies available to any remaining processes.
  if (children.some((child) => alive(child.pid)) || (nativeClient && alive(nativeClient.pid)))
    return;
  const processes = javaCleanup;
  if (processes) {
    processes.captureDescendants();
    if (processes.all().some((identity) => processes.alive(identity.pid))) return;
  }
  for (const build of temporaryBuilds) await rm(build, { recursive: true, force: true });
}

if (import.meta.main) {
  try {
    try {
      await main();
    } finally {
      try {
        await removeTemporaryBuilds();
      } finally {
        releaseCancellation?.();
      }
    }
  } catch (error: unknown) {
    printError(error instanceof Error ? error.message : error);
    process.exitCode = 1;
  }
}
