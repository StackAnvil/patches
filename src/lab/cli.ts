import { flatpakWaylandArguments, nativeWaylandEnvironment, waylandTool } from "./wayland.ts";
import { labExecute, labIO, labValue, labError, runLabCommand } from "../lab/effect-runtime.ts";
import type { LabError } from "../lab/effect-runtime.ts";
import { spawn } from "node:child_process";
import { closeSync, existsSync, lstatSync, openSync, readFileSync } from "node:fs";
import { chmod, copyFile, mkdir, readFile, writeFile } from "node:fs/promises";
import { homedir } from "node:os";
import { dirname, join, resolve } from "node:path";
import { Clock, type Config, DateTime, Effect, Schema } from "effect";
import { root } from "../model.ts";
import { artifact } from "../client-artifacts.ts";
import { installPrism, prismInstance as javaInstance } from "../prism.ts";
import { activeDisplay, displayEnv, ensureDisplay, stopDisplay } from "./display.ts";
import { vmMain } from "./vm.ts";
import { claimLease, listLeases, type Lease } from "./lease.ts";
import { isOneOf, parseJson, encodeIndentedJson, optionalEnv } from "../guards.ts";
import { print, printError } from "../output.ts";
import { pinnedBedrockRelease } from "../bedrock-release.ts";

const privateRoot = join(root, ".stackanvil", "lab");
const processFile = join(privateRoot, "processes.json");
const serverHomeEffect = optionalEnv("BEDROCK_SERVER_HOME").pipe(
  Effect.map((home) => resolve(home ?? join(homedir(), "bedrock-server"))),
);
const bedrockHomeEffect = optionalEnv("BEDROCK_ON_LINUX_HOME").pipe(
  Effect.map((home) => resolve(home ?? join(homedir(), ".local", "share", "bedrock-on-linux"))),
);
const prismHome = join(
  homedir(),
  ".var",
  "app",
  "org.prismlauncher.PrismLauncher",
  "data",
  "PrismLauncher",
  "instances",
);
const services = ["server", "viaproxy", "java"] as const;
type Service = (typeof services)[number];
type Managed = Partial<
  Record<
    Service,
    {
      pid: number;
      startedAt: string;
      command: string;
    }
  >
>;
function alive(pid: number): boolean {
  try {
    process.kill(pid, 0);
    return true;
  } catch {
    return false;
  }
}
function groupAlive(pid: number): boolean {
  try {
    process.kill(-pid, 0);
    return true;
  } catch {
    return false;
  }
}
function bootTime(): number {
  const seconds = /^btime (\d+)$/mu.exec(readFileSync("/proc/stat", "utf8"))?.[1];
  if (seconds === undefined) throw new Error("The kernel boot time is unavailable.");
  return Number(seconds) * 1000;
}
/**
 * processes.json outlives reboots, and the kernel then reuses its process group IDs. A group
 * belongs to the lab only if the lab started it during the current boot.
 */
export function managedAlive(
  entry: { pid: number; startedAt: string },
  bootedAt = bootTime(),
): boolean {
  return Date.parse(entry.startedAt) >= bootedAt && groupAlive(entry.pid);
}
const ManagedProcessSchema = Schema.Struct({
  pid: Schema.Finite,
  startedAt: Schema.String,
  command: Schema.String,
});
const ManagedSchema = Schema.Struct({
  server: Schema.optionalKey(ManagedProcessSchema),
  viaproxy: Schema.optionalKey(ManagedProcessSchema),
  java: Schema.optionalKey(ManagedProcessSchema),
});
const managedEffect = Effect.fn("Lab.managed")(function* () {
  if (!existsSync(processFile)) return {};
  const managedText = yield* labIO("managed", async () => readFile(processFile, "utf8"));
  const managed: Managed = parseJson(ManagedSchema, managedText);
  return managed;
});
const saveEffect = Effect.fn("Lab.save")(function* (entries: Managed) {
  yield* labIO("save", async () => mkdir(privateRoot, { recursive: true, mode: 0o700 }));
  yield* labIO("save", async () =>
    writeFile(processFile, `${JSON.stringify(entries, null, 2)}\n`, { mode: 0o600 }),
  );
}, Effect.uninterruptible);
const matchingProcessesEffect = Effect.fn("Lab.matchingProcesses")(function* (
  service: Service,
  argument?: string,
) {
  const output = yield* labExecute("ps", ["-eo", "pid=,args="], { maxBuffer: 4 * 1024 * 1024 });
  const pattern =
    service === "server"
      ? /(?:^|\s)(?:\.\/|[^ ]*\/)bedrock_server(?:\s|$)/u
      : service === "viaproxy"
        ? /\bViaProxy(?:-[^ ]*)?\.jar\b.*\bcli\b/u
        : /^\S*java(?:\s|$).*\borg\.prismlauncher\.EntryPoint\b/u;
  return output.stdout.split("\n").flatMap((line) => {
    const [, pid, commandLine] = /^\s*(\d+)\s+(.+)$/u.exec(line) ?? [];
    return pid !== undefined &&
      commandLine !== undefined &&
      pattern.test(commandLine) &&
      (argument === undefined || commandLine.split(/\s+/u).includes(argument))
      ? [Number(pid)]
      : [];
  });
});
const viaProxyJarEffect = Effect.fn("Lab.viaProxyJar")(function* () {
  const configured = yield* optionalEnv("VIAPROXY_JAR");
  return configured ? resolve(configured) : yield* labIO("viaProxyJar", () => artifact("viaproxy"));
});
const serviceCommandEffect = Effect.fn("Lab.serviceCommand")(function* (
  service: Service,
): Effect.fn.Return<
  {
    program: string;
    args: string[];
    cwd: string;
    env?: NodeJS.ProcessEnv;
  },
  LabError | Config.ConfigError
> {
  if (service === "server") {
    const serverHome = yield* serverHomeEffect;
    const program = join(serverHome, "bedrock_server");
    if (!existsSync(program))
      return yield* labError("serviceCommand", new Error(`Bedrock server missing: ${program}`));
    return {
      program,
      args: [],
      cwd: serverHome,
      env: { ...process.env, LD_LIBRARY_PATH: serverHome },
    };
  }
  if (service === "viaproxy") {
    const jar = yield* viaProxyJarEffect();
    if (!existsSync(jar))
      return yield* labError(
        "serviceCommand",
        new Error(`ViaProxy JAR missing: ${jar}. Run bun run build viaproxy.`),
      );
    const bind = (yield* optionalEnv("STACKANVIL_VIAPROXY_BIND")) ?? "127.0.0.1:25568";
    const target = (yield* optionalEnv("STACKANVIL_BEDROCK_TARGET")) ?? "127.0.0.1:19132";
    const version =
      (yield* optionalEnv("STACKANVIL_BEDROCK_VERSION")) ??
      `Bedrock ${yield* labIO("serviceCommand", async () => pinnedBedrockRelease())}`;
    const auth = (yield* optionalEnv("STACKANVIL_VIAPROXY_AUTH")) ?? "NONE";
    return {
      program: Bun.which("java") ?? "java",
      args: [
        "-DskipUpdateCheck",
        "-jar",
        jar,
        "cli",
        "--bind-address",
        bind,
        "--target-address",
        target,
        "--target-version",
        version,
        "--auth-method",
        auth,
        "--log-ips",
        "false",
      ],
      cwd: root,
    };
  }
  if (!existsSync(join(prismHome, javaInstance, "instance.cfg"))) {
    return yield* labError(
      "serviceCommand",
      new Error(`Prism instance missing: ${javaInstance}. Set STACKANVIL_JAVA_INSTANCE.`),
    );
  }
  if (!Bun.which("flatpak"))
    return yield* labError(
      "serviceCommand",
      new Error("Flatpak is required to launch the PrismLauncher instance."),
    );
  const server = (yield* optionalEnv("STACKANVIL_JAVA_SERVER")) ?? "127.0.0.1:25568";
  return {
    program: "flatpak",
    args: ["run", "org.prismlauncher.PrismLauncher", "--launch", javaInstance, "--server", server],
    cwd: root,
  };
});
/**
 * Names what a lab service holds on this host. The server runs in place in its install, with that
 * install's world and port. ViaProxy listens on its bind address.
 */
function serviceResource(service: Service, command: { args: string[]; cwd: string }) {
  if (service === "server") return `bedrock-server:${command.cwd}`;
  if (service !== "viaproxy") return undefined;
  const bind = command.args[command.args.indexOf("--bind-address") + 1] ?? "";
  const port = /:(\d+)$/u.exec(bind)?.[1];
  return port ? `port:tcp:${port}` : undefined;
}
const startEffect = Effect.fn("Lab.start")(function* (service: Service) {
  const entries = yield* managedEffect();
  if (entries[service] && managedAlive(entries[service])) {
    print(`${service} is already running under this lab (PID ${entries[service].pid}).`);
    return;
  }
  // The server lease below also finds an unleased server of the same install, and a ViaProxy
  // counts only on the same bind address. Integration servers and proxies use their own copies
  // and ports, so they do not block the lab.
  const viaProxyBind =
    service === "viaproxy"
      ? ((yield* optionalEnv("STACKANVIL_VIAPROXY_BIND")) ?? "127.0.0.1:25568")
      : undefined;
  const external =
    service === "server" ? [] : yield* matchingProcessesEffect(service, viaProxyBind);
  if (external.length > 0) {
    print(
      `${service} is already running outside this lab (PID ${external.join(", ")}). It will not be restarted or stopped by the lab.`,
    );
    return;
  }
  if (service === "java")
    print(`Prepared Prism instance: ${yield* labIO("start", async () => installPrism())}`);
  const command = yield* serviceCommandEffect(service);
  const isolated =
    service === "java" ? yield* labIO("start", async () => displayEnv(true)) : undefined;
  if (service === "java") {
    const environment =
      isolated ??
      ((yield* optionalEnv("STACKANVIL_USE_DESKTOP")) === "1"
        ? nativeWaylandEnvironment(process.env)
        : undefined);
    if (!environment)
      return yield* labError(
        "start",
        new Error("A native Wayland display is required before launching Java."),
      );
    command.args.splice(1, 0, ...flatpakWaylandArguments(environment));
    command.env = environment;
  }
  yield* labIO("start", async () => mkdir(privateRoot, { recursive: true, mode: 0o700 }));
  const resource = serviceResource(service, command);
  const lease: Lease | undefined = resource
    ? yield* labIO("start", async () => claimLease(resource, `lab ${service}`))
    : undefined;
  let retained = false;
  // A successful registry write transfers ownership to the persistent lab.
  return yield* Effect.acquireUseRelease(
    labValue("start service", () => {
      const log = openSync(join(privateRoot, `${service}.log`), "a", 0o600);
      try {
        const child = spawn(command.program, command.args, {
          cwd: command.cwd,
          env: command.env ?? process.env,
          detached: true,
          stdio: ["ignore", log, log],
        });
        child.on("error", () => {});
        return child;
      } finally {
        closeSync(log);
      }
    }),
    (child) =>
      Effect.gen(function* () {
        child.unref();
        const pid = child.pid;
        if (!pid) return yield* labError("start", new Error(`Could not start ${service}.`));
        if (lease) yield* labIO("start", async () => lease.transfer(pid));
        yield* Effect.sleep(1500);
        if (!alive(child.pid))
          return yield* labError(
            "start",
            new Error(`${service} exited. Read the private ${service}.log.`),
          );
        const now = yield* DateTime.now;
        entries[service] = {
          pid: child.pid,
          startedAt: DateTime.formatIso(now),
          command: command.program,
        };
        yield* saveEffect(entries);
        retained = true;
        print(`Started ${service} (PID ${child.pid}).`);
      }),
    ({ pid }) =>
      retained
        ? Effect.void
        : !pid
          ? labIO("release lease", async () => lease?.release()).pipe(Effect.orDie)
          : Effect.gen(function* () {
              yield* labValue("stop unrecorded service", () => {
                if (groupAlive(pid)) process.kill(-pid, "SIGINT");
              });
              for (let attempt = 0; attempt < 40 && groupAlive(pid); attempt++)
                yield* Effect.sleep(250);
              if (groupAlive(pid))
                return yield* labError(
                  "stop unrecorded service",
                  new Error(`Unrecorded service process group ${pid} remains alive.`),
                );
              if (lease) yield* labIO("release lease", async () => lease.release());
            }).pipe(Effect.orDie),
  );
});
const stopEffect = Effect.fn("Lab.stop")(function* (service: Service) {
  const entries = yield* managedEffect();
  const { [service]: entry, ...remaining } = entries;
  if (!entry || !managedAlive(entry)) {
    print(`${service} is not running under this lab.`);
    yield* saveEffect(remaining);
    return;
  }
  process.kill(-entry.pid, "SIGINT");
  for (let i = 0; i < 40 && groupAlive(entry.pid); i++) yield* Effect.sleep(250);
  if (groupAlive(entry.pid))
    return yield* labError(
      "stop",
      new Error(`${service} did not stop. Process group ${entry.pid} was left running.`),
    );
  yield* saveEffect(remaining);
  print(`Stopped ${service}.`);
}, Effect.uninterruptible);
const statusEffect = Effect.fn("Lab.status")(function* () {
  const display = yield* labIO("status", async () => activeDisplay());
  print(`display: ${display ? `isolated ${display.display} (PID ${display.pid})` : "stopped"}`);
  const entries = yield* managedEffect();
  for (const service of ["server", "viaproxy", "java"] as const) {
    const entry = entries[service];
    const external = yield* matchingProcessesEffect(service);
    print(
      `${service}: ${entry && managedAlive(entry) ? `managed process group ${entry.pid}` : external.length > 0 ? `external PID ${external.join(", ")}` : "stopped"}`,
    );
  }
});
const credentialFiles = [
  "msa/token.json",
  "winegdk-preauth/device.json",
  "winegdk-preauth/device-key.pem",
];
const snapshotCredentialsEffect = Effect.fn("Lab.snapshotCredentials")(function* () {
  const destination = join(privateRoot, "credentials", "bedrock-on-linux");
  const bedrockHome = yield* bedrockHomeEffect;
  yield* labIO("snapshotCredentials", async () =>
    mkdir(destination, { recursive: true, mode: 0o700 }),
  );
  yield* labIO("snapshotCredentials", async () => chmod(destination, 0o700));
  const copied: string[] = [];
  for (const file of credentialFiles) {
    const source = join(bedrockHome, file);
    if (!existsSync(source)) continue;
    if (!lstatSync(source).isFile())
      return yield* labError(
        "snapshotCredentials",
        new Error(`Credential source must be a regular file: ${file}`),
      );
    const target = join(destination, file);
    yield* labIO("snapshotCredentials", async () =>
      mkdir(dirname(target), { recursive: true, mode: 0o700 }),
    );
    yield* labIO("snapshotCredentials", async () => chmod(dirname(target), 0o700));
    yield* labIO("snapshotCredentials", async () => copyFile(source, target));
    yield* labIO("snapshotCredentials", async () => chmod(target, 0o600));
    copied.push(file);
  }
  if (copied.length === 0)
    return yield* labError(
      "snapshotCredentials",
      new Error(`No known BedrockOnLinux credential files found under ${bedrockHome}.`),
    );
  print(
    `Copied ${copied.length} credential files to ignored private directory ${destination}. File contents were not displayed.`,
  );
});
const jvmEffect = Effect.fn("Lab.jvm")(function* (args: string[]) {
  const [action, pidText, third] = args;
  if (action === "list") {
    const { stdout } = yield* labExecute("jcmd", ["-l"]);
    print(stdout.trimEnd());
    return;
  }
  const pid = Number(pidText);
  if (!Number.isInteger(pid) || pid <= 0 || !alive(pid))
    return yield* labError("jvm", new Error("Supply a running local JVM PID."));
  let command: string[];
  switch (action) {
    case "threads": {
      command = ["Thread.print", "-l"];
      break;
    }
    case "properties": {
      command = ["VM.system_properties"];
      break;
    }
    case "jfr-start": {
      command = [
        "JFR.start",
        `name=stackanvil-${pid}`,
        "settings=profile",
        `filename=${join(privateRoot, `jfr-${pid}.jfr`)}`,
      ];
      break;
    }
    case "jfr-dump": {
      command = [
        "JFR.dump",
        `name=stackanvil-${pid}`,
        `filename=${join(privateRoot, `jfr-${pid}.jfr`)}`,
      ];
      break;
    }
    case "jfr-stop": {
      command = ["JFR.stop", `name=stackanvil-${pid}`];
      break;
    }
    case "agent": {
      if (!third || !existsSync(resolve(third)))
        return yield* labError("jvm", new Error("Supply an existing local agent JAR."));
      yield* labIO("jvm", async () =>
        mkdir(join(privateRoot, "agent-attach"), { recursive: true, mode: 0o700 }),
      );
      yield* labExecute("javac", [
        "--add-modules",
        "jdk.attach",
        "-d",
        join(privateRoot, "agent-attach"),
        join(root, "src", "lab", "AttachAgent.java"),
      ]);
      yield* labExecute("java", [
        "--add-modules",
        "jdk.attach",
        "-cp",
        join(privateRoot, "agent-attach"),
        "AttachAgent",
        String(pid),
        resolve(third),
      ]);
      print(`Attached Java agent to PID ${pid}.`);
      return;
    }
    case "native-agent": {
      if (!third || !existsSync(resolve(third)))
        return yield* labError("jvm", new Error("Supply an existing local JVMTI library."));
      command = ["JVMTI.agent_load", resolve(third)];
      break;
    }
    default: {
      return yield* labError(
        "jvm",
        new Error(
          "Usage: bun run lab jvm <list|threads|properties|jfr-start|jfr-dump|jfr-stop|agent|native-agent> [pid] [agent file]",
        ),
      );
    }
  }
  yield* labIO("jvm", async () => mkdir(privateRoot, { recursive: true, mode: 0o700 }));
  const { stdout, stderr } = yield* labExecute("jcmd", [String(pid), ...command], {
    maxBuffer: 32 * 1024 * 1024,
  });
  if (action === "properties" || action === "threads") {
    const file = join(privateRoot, `${action}-${pid}-${yield* Clock.currentTimeMillis}.txt`);
    yield* labIO("jvm", async () => writeFile(file, stdout + stderr, { mode: 0o600 }));
    print(`Private JVM diagnostic: ${file}`);
  } else print((stdout + stderr).trimEnd());
});
const doctorEffect = Effect.fn("Lab.doctor")(function* () {
  const viaProxy = yield* Effect.orElseSucceed(viaProxyJarEffect(), () => "missing");
  const serverHome = yield* serverHomeEffect;
  const bedrockHome = yield* bedrockHomeEffect;
  print(
    encodeIndentedJson({
      server: existsSync(join(serverHome, "bedrock_server")) ? serverHome : "missing",
      viaProxy: existsSync(viaProxy) ? viaProxy : "missing",
      bedrockOnLinux: existsSync(bedrockHome) ? bedrockHome : "missing",
      prismInstance: existsSync(join(prismHome, javaInstance, "instance.cfg"))
        ? javaInstance
        : "missing",
      jcmd: Bun.which("jcmd") ?? "missing",
      sway: waylandTool("sway") ?? "missing",
      swaymsg: waylandTool("swaymsg") ?? "missing",
      grim: waylandTool("grim") ?? "missing",
      recorder: waylandTool("wf-recorder") ?? "missing",
      pactl: Bun.which("pactl") ?? "missing",
      capture: existsSync(join(root, "src", "capture", "cli.ts")) ? "available" : "missing",
    }),
  );
  yield* statusEffect();
});
export const mainEffect = Effect.fn("Lab.main")(function* (args?: readonly string[]) {
  const [command, action, ...rest] = args ?? Bun.argv.slice(2);
  if (command === "vm") return yield* vmMain(action ? [action, ...rest] : []);
  if (command === "doctor") return yield* doctorEffect();
  if (command === "status") return yield* statusEffect();
  if (command === "display" && action === "start") {
    const display = yield* labIO("main", async () => ensureDisplay());
    print(display);
    return;
  }
  if (command === "display" && action === "stop")
    return yield* labIO("main", async () => stopDisplay());
  if (command === "credentials" && action === "snapshot") return yield* snapshotCredentialsEffect();
  if (command === "leases") {
    const holders = yield* labIO("leases", async () => listLeases());
    print(holders.length > 0 ? encodeIndentedJson(holders) : "No lab resource is leased.");
    return;
  }
  if (command === "java" && action === "prepare") {
    const instance = yield* labIO("main", async () => installPrism());
    print(instance);
    return;
  }
  if (command === "jvm" && action) return yield* jvmEffect([action, ...rest]);
  if (
    command !== undefined &&
    isOneOf(services, command) &&
    (action === "start" || action === "stop")
  ) {
    return yield* action === "start" ? startEffect(command) : stopEffect(command);
  }
  if (command === "up") {
    if ((yield* optionalEnv("STACKANVIL_USE_DESKTOP")) !== "1")
      yield* labIO("main", async () => ensureDisplay());
    for (const service of ["server", "viaproxy", "java"] as const) yield* startEffect(service);
    return;
  }
  if (command === "down") {
    for (const service of ["java", "viaproxy", "server"] as const) yield* stopEffect(service);
    if ((yield* optionalEnv("STACKANVIL_USE_DESKTOP")) !== "1")
      yield* labIO("main", async () => stopDisplay());
    return;
  }
  return yield* labError(
    "main",
    new Error(
      "Usage: bun run lab <doctor|status|leases|credentials snapshot|server start|viaproxy start|java start|up|down|jvm ...|vm ...>",
    ),
  );
});
if (import.meta.main) {
  try {
    await runLabCommand(mainEffect());
  } catch (error: unknown) {
    printError(error instanceof Error ? error.message : error);
    process.exitCode = 1;
  }
}
